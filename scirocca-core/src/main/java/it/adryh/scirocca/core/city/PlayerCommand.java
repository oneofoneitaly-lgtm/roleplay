package it.adryh.scirocca.core.city;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Comando riservato ai giocatori, definito da due funzioni: esecuzione e completamento. */
public final class PlayerCommand implements TabExecutor {

    private final City city;
    private final BiConsumer<Player, String[]> action;
    private final BiFunction<Player, String[], List<String>> completion;

    public PlayerCommand(City city, BiConsumer<Player, String[]> action,
                         BiFunction<Player, String[], List<String>> completion) {
        this.city = city;
        this.action = action;
        this.completion = completion;
    }

    public PlayerCommand(City city, BiConsumer<Player, String[]> action) {
        this(city, action, (player, args) -> City.playerNames(player, args[args.length - 1]));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (sender instanceof Player player) {
            action.accept(player, args);
        } else {
            city.send(sender, "players-only");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, String @NotNull [] args) {
        return sender instanceof Player player && args.length > 0 ? completion.apply(player, args) : List.of();
    }
}
