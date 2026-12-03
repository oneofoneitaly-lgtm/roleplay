package it.adryh.scirocca.economy;

import it.adryh.scirocca.api.SciroccaApi;
import it.adryh.scirocca.api.module.SciroccaModule;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

final class MarketModule implements SciroccaModule {

    static final String ID = "market";

    private final JavaPlugin plugin;
    private final SciroccaApi api;
    private MarketBoard board;
    private BukkitTask recovery;

    MarketModule(JavaPlugin plugin, SciroccaApi api) {
        this.plugin = plugin;
        this.api = api;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("bank");
    }

    @Override
    public void enable() {
        board = new MarketBoard(plugin);
        MarketCommands commands = new MarketCommands(plugin, api, board);
        bind("mercato", commands);
        bind("vendi", commands);

        long period = Math.max(1, plugin.getConfig().getInt("recovery.interval-minutes", 10)) * 60L * 20L;
        double rate = Math.max(0, Math.min(1, plugin.getConfig().getDouble("recovery.rate", 0.15)));
        recovery = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            board.recover(rate);
            board.save();
        }, period, period);
    }

    @Override
    public void disable() {
        if (recovery != null) {
            recovery.cancel();
            recovery = null;
        }
        if (board != null) {
            board.save();
            board = null;
        }
        bind("mercato", plugin);
        bind("vendi", plugin);
    }

    private void bind(String name, CommandExecutor executor) {
        PluginCommand command = plugin.getCommand(name);
        if (command != null) {
            command.setExecutor(executor);
        }
    }
}
