package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.core.text.Messages;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Alternativa testuale ai menu: /banca [saldo | movimenti | paga &lt;nome&gt; &lt;importo&gt; [causale]].
 * Lo staff ha in più /banca dai &lt;nome&gt; &lt;importo&gt;, usabile anche dalla console.
 */
final class BankCommand implements TabExecutor {

    private static final String ADMIN = "scirocca.admin";

    private final BankActions actions;
    private final Messages messages;

    BankCommand(BankActions actions, Messages messages) {
        this.actions = actions;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("dai")) {
            give(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            messages.send(sender, "players-only");
            return true;
        }
        String sub = args.length == 0 ? "saldo" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "saldo" -> actions.balance(player, account -> messages.send(player, "bank-balance",
                    Placeholder.unparsed("balance", Money.format(account.balanceCents()))));
            case "movimenti" -> actions.history(player, lines -> {
                messages.send(player, lines.isEmpty() ? "bank-history-empty" : "bank-history-header");
                lines.forEach(player::sendMessage);
            });
            case "paga" -> pay(player, args);
            default -> messages.send(player, "bank-usage");
        }
        return true;
    }

    private void pay(Player player, String[] args) {
        if (args.length < 3) {
            messages.send(player, "bank-usage");
            return;
        }
        OptionalLong amount = Money.parse(args[2]);
        if (amount.isEmpty() || amount.getAsLong() <= 0) {
            messages.send(player, "bank-invalid-amount");
            return;
        }
        String reason = args.length > 3
                ? String.join(" ", Arrays.copyOfRange(args, 3, args.length))
                : "Pagamento";
        actions.payByName(player, args[1], amount.getAsLong(), reason);
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            messages.send(sender, "no-permission");
            return;
        }
        if (args.length != 3) {
            messages.send(sender, "bank-give-usage");
            return;
        }
        OptionalLong amount = Money.parse(args[2]);
        if (amount.isEmpty() || amount.getAsLong() <= 0) {
            messages.send(sender, "bank-invalid-amount");
            return;
        }
        actions.give(sender, args[1], amount.getAsLong());
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, String @NotNull [] args) {
        if (args.length == 1) {
            return matching(sender.hasPermission(ADMIN)
                    ? List.of("saldo", "paga", "movimenti", "dai")
                    : List.of("saldo", "paga", "movimenti"), args[0]);
        }
        boolean wantsName = args.length == 2 && (args[0].equalsIgnoreCase("paga")
                || (args[0].equalsIgnoreCase("dai") && sender.hasPermission(ADMIN)));
        if (wantsName && sender instanceof Player viewer) {
            return matching(Bukkit.getOnlinePlayers().stream()
                    .filter(viewer::canSee)
                    .map(Player::getName)
                    .toList(), args[1]);
        }
        return List.of();
    }

    private static List<String> matching(List<String> options, String typed) {
        String prefix = typed.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }
}
