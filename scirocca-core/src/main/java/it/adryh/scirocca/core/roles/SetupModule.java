package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * /sciroccasetup (console o admin): crea in LuckPerms tutti i gradi staff, i VIP e i suffissi youtuber, media,
 * partner. Con un nome ({@code /sciroccasetup Adryhh_}) imposta quel giocatore come founder.
 */
public final class SetupModule implements SciroccaModule, TabExecutor {

    private final City city;
    private BukkitTask running;

    public SetupModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "setup";
    }

    @Override
    public void enable() {
        city.bind("sciroccasetup", this);
    }

    @Override
    public void disable() {
        if (running != null) {
            running.cancel();
            running = null;
        }
        city.unbind("sciroccasetup");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            sender.sendMessage(Component.text("Solo gli admin possono usare questo comando."));
            return true;
        }
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            sender.sendMessage(Component.text("LuckPerms non e' installato: mettilo in plugins/ e riavvia."));
            return true;
        }
        if (running != null) {
            sender.sendMessage(Component.text("Setup gia' in corso."));
            return true;
        }
        List<String> commands = new ArrayList<>();
        try (InputStream in = city.plugin().getResource("luckperms-setup.txt")) {
            if (in == null) {
                sender.sendMessage(Component.text("File luckperms-setup.txt mancante nel jar."));
                return true;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    commands.add(line);
                }
            }
        } catch (IOException exception) {
            sender.sendMessage(Component.text("Errore di lettura: " + exception.getMessage()));
            return true;
        }
        if (args.length >= 1) {
            commands.add("lp user " + args[0] + " parent set founder");
        }
        sender.sendMessage(Component.text("Setup LuckPerms: " + commands.size() + " comandi in arrivo..."));
        int[] index = {0};
        running = Bukkit.getScheduler().runTaskTimer(city.plugin(), () -> {
            for (int i = 0; i < 5 && index[0] < commands.size(); i++) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commands.get(index[0]++));
            }
            if (index[0] >= commands.size()) {
                sender.sendMessage(Component.text("Setup finito: gradi staff, VIP e suffissi creati."
                        + (args.length >= 1 ? " " + args[0] + " e' founder." : "")));
                if (running != null) {
                    running.cancel();
                    running = null;
                }
            }
        }, 1L, 2L);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, String @NotNull [] args) {
        return args.length == 1 ? City.playerNames(sender, args[0]) : List.of();
    }
}
