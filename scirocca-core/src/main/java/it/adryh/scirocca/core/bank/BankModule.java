package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.bank.BankTransferEvent;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.text.Messages;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Collega la banca al gioco: apertura conti, comando, menu olografici e notifiche. */
public final class BankModule implements SciroccaModule, Listener {

    private static final String PROVIDER_ID = "scirocca:bank";

    private final JavaPlugin plugin;
    private final BankService bank;
    private final InteractionService interactions;
    private final Messages messages;
    private final Executor mainThread;

    public BankModule(JavaPlugin plugin, BankService bank, InteractionService interactions,
                      Messages messages, Executor mainThread) {
        this.plugin = plugin;
        this.bank = bank;
        this.interactions = interactions;
        this.messages = messages;
        this.mainThread = mainThread;
    }

    @Override
    public String id() {
        return "bank";
    }

    @Override
    public void enable() {
        BankActions actions = new BankActions(plugin, bank, messages, mainThread);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        interactions.registerProvider(PROVIDER_ID, 50, new BankInspectionProvider(plugin, actions, messages, interactions));

        BankCommand executor = new BankCommand(actions, messages);
        PluginCommand command = plugin.getCommand("banca");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        // Utile dopo un /reload o un avvio lento del database.
        Bukkit.getOnlinePlayers().forEach(this::openAccount);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        interactions.unregisterProvider(PROVIDER_ID);
        PluginCommand command = plugin.getCommand("banca");
        if (command != null) {
            command.setExecutor(plugin);
            command.setTabCompleter(null);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        openAccount(event.getPlayer());
    }

    @EventHandler
    public void onTransfer(BankTransferEvent event) {
        UUID recipientId = event.request().to().playerUuid().orElse(null);
        if (recipientId == null) {
            return;
        }
        Player recipient = Bukkit.getPlayer(recipientId);
        // Le entrate dalla tesoreria (es. vendite) sono notificate dal modulo che le genera.
        if (recipient == null || event.request().from().equals(AccountId.TREASURY)) {
            return;
        }
        messages.send(recipient, "bank-received",
                Placeholder.unparsed("amount", Money.format(event.request().amountCents())),
                Placeholder.unparsed("reason", event.request().reason()));
        recipient.playSound(recipient.getLocation(), "minecraft:entity.experience_orb.pickup", 0.6f, 1.4f);
    }

    private void openAccount(Player player) {
        bank.openAccount(AccountId.player(player.getUniqueId()), player.getName())
                .whenComplete((account, error) -> {
                    if (error != null) {
                        plugin.getLogger().log(Level.SEVERE, "Conto non aperto per " + player.getName(), error);
                    }
                });
    }
}
