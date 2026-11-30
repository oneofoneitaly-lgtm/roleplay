package it.adryh.scirocca.core.interaction;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.text.Messages;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Gesto di apertura: accovacciato + click destro a mano vuota su un giocatore, un'entità
 * o un blocco speciale. In alternativa il comando /ispeziona.
 */
public final class InteractionModule implements SciroccaModule, Listener {

    private static final int TICK_PERIOD = 2;
    private static final long OPEN_COOLDOWN_MILLIS = 400;
    private static final int COMMAND_REACH = 5;

    private final JavaPlugin plugin;
    private final InteractionServiceImpl service;
    private final Messages messages;
    private final Map<UUID, Long> lastOpen = new HashMap<>();
    private BukkitTask ticker;

    public InteractionModule(JavaPlugin plugin, InteractionServiceImpl service, Messages messages) {
        this.plugin = plugin;
        this.service = service;
        this.messages = messages;
    }

    @Override
    public String id() {
        return "interaction";
    }

    @Override
    public void enable() {
        service.start();
        service.registerProvider(DefaultInspectors.ID, 100, new DefaultInspectors(messages));
        Bukkit.getPluginManager().registerEvents(this, plugin);
        ticker = Bukkit.getScheduler().runTaskTimer(
                plugin, () -> service.tick(TICK_PERIOD), TICK_PERIOD, TICK_PERIOD);
        PluginCommand command = plugin.getCommand("ispeziona");
        if (command != null) {
            command.setExecutor(inspectCommand());
        }
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        service.unregisterProvider(DefaultInspectors.ID);
        service.stop();
        lastOpen.clear();
        PluginCommand command = plugin.getCommand("ispeziona");
        if (command != null) {
            command.setExecutor(plugin);
        }
    }

    private CommandExecutor inspectCommand() {
        return (sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                messages.send(sender, "players-only");
                return true;
            }
            service.close(player);
            Entity entity = player.getTargetEntity(COMMAND_REACH);
            if (entity != null && service.open(player, new InspectionTarget.OfEntity(entity))) {
                return true;
            }
            Block block = player.getTargetBlockExact(COMMAND_REACH);
            if (block == null || !service.open(player, new InspectionTarget.OfBlock(block))) {
                messages.send(player, "nothing-to-inspect");
            }
            return true;
        };
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityRightClick(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        Player player = event.getPlayer();
        if (service.isMenuEntity(clicked)) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                service.click(player, clicked);
            }
            return;
        }
        if (!event.isCancelled() && event.getHand() == EquipmentSlot.HAND
                && service.clickThrough(player, clicked)) {
            event.setCancelled(true);
            return;
        }
        // Se un altro plugin (protezioni, NPC) ha già annullato l'evento, lo rispettiamo.
        if (event.isCancelled() || event.getHand() != EquipmentSlot.HAND || !isInspectGesture(player)) {
            return;
        }
        if (offCooldown(player) && service.open(player, new InspectionTarget.OfEntity(clicked))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (service.isMenuEntity(event.getAttacked())) {
            event.setCancelled(true);
            service.click(event.getPlayer(), event.getAttacked());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockRightClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || block == null
                || event.useInteractedBlock() == Event.Result.DENY) {
            return;
        }
        if (service.clickThrough(event.getPlayer(), block)) {
            event.setCancelled(true);
            return;
        }
        if (!isInspectGesture(event.getPlayer())) {
            return;
        }
        if (offCooldown(event.getPlayer())
                && service.open(event.getPlayer(), new InspectionTarget.OfBlock(block))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer());
        lastOpen.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        service.close(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        service.close(event.getPlayer());
    }

    private static boolean isInspectGesture(Player player) {
        return player.isSneaking() && player.getInventory().getItemInMainHand().getType().isAir();
    }

    private boolean offCooldown(Player player) {
        long now = System.currentTimeMillis();
        Long previous = lastOpen.get(player.getUniqueId());
        if (previous != null && now - previous < OPEN_COOLDOWN_MILLIS) {
            return false;
        }
        lastOpen.put(player.getUniqueId(), now);
        return true;
    }
}
