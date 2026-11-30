package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.Account;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.Transaction;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.bank.TransferResult;
import it.adryh.scirocca.core.text.Messages;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Operazioni condivise da comando e menu. Tutte le callback tornano sul thread principale. */
final class BankActions {

    static final int HISTORY_SIZE = 5;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());

    private final JavaPlugin plugin;
    private final BankService bank;
    private final Messages messages;
    private final Executor mainThread;

    BankActions(JavaPlugin plugin, BankService bank, Messages messages, Executor mainThread) {
        this.plugin = plugin;
        this.bank = bank;
        this.messages = messages;
        this.mainThread = mainThread;
    }

    void balance(Player player, Consumer<Account> onResult) {
        deliver(player, bank.find(AccountId.player(player.getUniqueId())), found -> {
            if (found.isPresent()) {
                onResult.accept(found.get());
            } else {
                messages.send(player, "bank-no-account");
            }
        });
    }

    /** Restituisce le righe già formattate dal punto di vista del giocatore. */
    void history(Player player, Consumer<List<Component>> onResult) {
        AccountId own = AccountId.player(player.getUniqueId());
        deliver(player, bank.history(own, HISTORY_SIZE), transactions -> onResult.accept(
                transactions.stream().map(transaction -> describe(own, transaction)).toList()));
    }

    private Component describe(AccountId own, Transaction transaction) {
        boolean incoming = transaction.to().equals(own);
        return messages.get(incoming ? "bank-history-in" : "bank-history-out",
                Placeholder.unparsed("date", DATE.format(transaction.createdAt())),
                Placeholder.unparsed("amount", Money.format(transaction.amountCents())),
                Placeholder.unparsed("reason", transaction.reason()));
    }

    /** Cerca il destinatario per nome (anche offline) e paga. */
    void payByName(Player sender, String recipientName, long cents, String reason) {
        deliver(sender, bank.findByName(recipientName), found -> {
            if (found.isEmpty()) {
                messages.send(sender, "player-unknown", Placeholder.unparsed("player", recipientName));
                return;
            }
            Account recipient = found.get();
            AccountId own = AccountId.player(sender.getUniqueId());
            if (recipient.id().equals(own)) {
                messages.send(sender, "bank-self");
                return;
            }
            pay(sender, TransferRequest.of(own, recipient.id(), cents, TransactionType.PAYMENT, reason),
                    recipient.name());
        });
    }

    /** Accredito dello staff dalla tesoreria; il destinatario può essere offline. */
    void give(CommandSender staff, String recipientName, long cents) {
        bank.findByName(recipientName).thenCompose(found -> {
            if (found.isEmpty()) {
                return CompletableFuture.completedFuture(Optional.<Account>empty());
            }
            TransferRequest request = TransferRequest.of(AccountId.TREASURY, found.get().id(), cents,
                    TransactionType.ADMIN, "Accredito staff: " + staff.getName());
            return bank.transfer(request).thenApply(result -> {
                if (!result.successful()) {
                    throw new IllegalStateException("Accredito rifiutato: " + result.status());
                }
                return found;
            });
        }).whenCompleteAsync((recipient, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Accredito fallito", error);
                messages.send(staff, "bank-error");
                return;
            }
            if (recipient.isEmpty()) {
                messages.send(staff, "player-unknown", Placeholder.unparsed("player", recipientName));
                return;
            }
            String amount = Money.format(cents);
            messages.send(staff, "bank-given", Placeholder.unparsed("amount", amount),
                    Placeholder.unparsed("player", recipient.get().name()));
            // Le entrate dalla tesoreria non vengono notificate in automatico.
            recipient.get().id().playerUuid().map(Bukkit::getPlayer).ifPresent(online ->
                    messages.send(online, "bank-received", Placeholder.unparsed("amount", amount),
                            Placeholder.unparsed("reason", "Accredito staff")));
        }, mainThread);
    }

    /** Esegue una richiesta già costruita; la stessa richiesta non può essere addebitata due volte. */
    void pay(Player sender, TransferRequest request, String recipientName) {
        if (request.amountCents() > maximumTransfer()) {
            messages.send(sender, "bank-over-limit",
                    Placeholder.unparsed("limit", Money.format(maximumTransfer())));
            return;
        }
        deliver(sender, bank.transfer(request), result -> report(sender, request, recipientName, result));
    }

    private void report(Player sender, TransferRequest request, String recipientName, TransferResult result) {
        switch (result.status()) {
            case SUCCESS -> {
                messages.send(sender, "bank-sent",
                        Placeholder.unparsed("amount", Money.format(request.amountCents())),
                        Placeholder.unparsed("player", recipientName),
                        Placeholder.unparsed("balance", Money.format(result.senderBalanceCents())));
                sender.playSound(sender.getLocation(), "minecraft:block.note_block.chime", 0.7f, 1.6f);
            }
            case INSUFFICIENT_FUNDS -> messages.send(sender, "bank-insufficient");
            case UNKNOWN_ACCOUNT -> messages.send(sender, "bank-no-account");
            case DUPLICATE -> messages.send(sender, "bank-duplicate");
        }
    }

    private long maximumTransfer() {
        return Money.parse(plugin.getConfig().getString("bank.max-transfer", "100000.00"))
                .orElse(10_000_000L);
    }

    private <T> void deliver(Player player, CompletableFuture<T> future, Consumer<T> onSuccess) {
        future.whenCompleteAsync((value, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Operazione bancaria fallita", error);
                if (player.isOnline()) {
                    messages.send(player, "bank-error");
                }
                return;
            }
            if (player.isOnline()) {
                onSuccess.accept(value);
            }
        }, mainThread);
    }
}
