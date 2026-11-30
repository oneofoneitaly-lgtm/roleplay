package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.bank.TransferResult;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.text.Theme;
import it.adryh.scirocca.core.db.Database;
import it.adryh.scirocca.core.text.Messages;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Servizi condivisi dai moduli della città. */
public record City(
        JavaPlugin plugin,
        CitySettings settings,
        Database database,
        CityRepository repository,
        BankService bank,
        InteractionService interactions,
        Messages messages,
        Theme theme,
        Items items,
        Executor mainThread) {

    public static final String ADMIN = "scirocca.admin";
    /** Distanza massima per le azioni fatte di persona. */
    public static final double REACH = 6.0;

    /** Esegue {@code then} sul thread principale; gli errori finiscono in console e al giocatore. */
    public <T> void await(CommandSender receiver, CompletableFuture<T> future, Consumer<T> then) {
        future.whenCompleteAsync((value, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Operazione fallita", error);
                if (receiver != null) {
                    messages.send(receiver, "city-error");
                }
                return;
            }
            then.accept(value);
        }, mainThread);
    }

    /** Trasferimento con avviso in caso di fondi insufficienti; {@code paid} solo se riuscito. */
    public void charge(Player payer, TransferRequest request, Runnable paid) {
        await(payer, bank.transfer(request), result -> {
            if (result.successful()) {
                paid.run();
            } else if (result.status() == TransferResult.Status.INSUFFICIENT_FUNDS) {
                messages.send(payer, "bank-insufficient");
            } else if (result.status() == TransferResult.Status.DUPLICATE) {
                messages.send(payer, "bank-duplicate");
            } else {
                messages.send(payer, "bank-no-account");
            }
        });
    }

    public void send(CommandSender receiver, String key, TagResolver... placeholders) {
        messages.send(receiver, key, placeholders);
    }

    public static boolean near(Player one, Player other) {
        return other.isOnline()
                && one.getWorld().equals(other.getWorld())
                && one.getLocation().distanceSquared(other.getLocation()) <= REACH * REACH;
    }

    /** Giocatore connesso e visibile a chi digita il comando; avvisa se non c'è. */
    public Player onlinePlayer(Player asker, String name) {
        Player found = Bukkit.getPlayerExact(name);
        if (found == null || !asker.canSee(found)) {
            send(asker, "player-offline");
            return null;
        }
        return found;
    }

    public void bind(String name, TabExecutor executor) {
        PluginCommand command = plugin.getCommand(name);
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    public void unbind(String... names) {
        for (String name : names) {
            PluginCommand command = plugin.getCommand(name);
            if (command != null) {
                command.setExecutor(plugin);
                command.setTabCompleter(null);
            }
        }
    }

    public static List<String> matching(List<String> options, String typed) {
        String prefix = typed.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }

    public static List<String> playerNames(CommandSender viewer, String typed) {
        return matching(Bukkit.getOnlinePlayers().stream()
                .filter(other -> !(viewer instanceof Player player) || player.canSee(other))
                .map(Player::getName)
                .toList(), typed);
    }
}
