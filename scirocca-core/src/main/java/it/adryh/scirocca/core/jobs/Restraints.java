package it.adryh.scirocca.core.jobs;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import it.adryh.scirocca.core.city.City;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Persone ammanettate o a terra. Chi è bloccato non interagisce con il mondo;
 * da ammanettato cammina lentamente (si può scortare), a terra non si muove.
 */
public final class Restraints implements Listener {

    public enum Kind {
        CUFFED, DOWNED
    }

    private static final Set<String> ALLOWED_COMMANDS =
            Set.of("arrenditi", "chiama", "msg", "tell", "w", "r");

    private final City city;
    private final Map<UUID, EnumSet<Kind>> active = new HashMap<>();

    public Restraints(City city) {
        this.city = city;
    }

    public boolean has(Player player, Kind kind) {
        EnumSet<Kind> kinds = active.get(player.getUniqueId());
        return kinds != null && kinds.contains(kind);
    }

    public boolean isRestrained(Player player) {
        return active.containsKey(player.getUniqueId());
    }

    public void add(Player player, Kind kind) {
        active.computeIfAbsent(player.getUniqueId(), id -> EnumSet.noneOf(Kind.class)).add(kind);
        city.interactions().close(player);
        player.closeInventory();
        refreshEffects(player);
    }

    public void remove(Player player, Kind kind) {
        EnumSet<Kind> kinds = active.get(player.getUniqueId());
        if (kinds != null && kinds.remove(kind)) {
            if (kinds.isEmpty()) {
                active.remove(player.getUniqueId());
            }
            refreshEffects(player);
        }
    }

    /** Allo spegnimento nessuno deve restare con gli effetti addosso. */
    void releaseAll() {
        for (UUID uuid : Set.copyOf(active.keySet())) {
            active.remove(uuid);
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                refreshEffects(player);
            }
        }
    }

    private void refreshEffects(Player player) {
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.removePotionEffect(PotionEffectType.DARKNESS);
        if (has(player, Kind.CUFFED)) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 2, false, false));
        }
        if (has(player, Kind.DOWNED)) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.DARKNESS, PotionEffect.INFINITE_DURATION, 0, false, false));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (isRestrained(event.getPlayer())) {
            refreshEffects(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreAttack(PrePlayerAttackEntityEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamageOther(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && isRestrained(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && isRestrained(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (isRestrained(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && isRestrained(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent event) {
        // Perle e frutti: gli unici teletrasporti decisi dal giocatore senza comandi.
        PlayerTeleportEvent.TeleportCause cause = event.getCause();
        if (isRestrained(event.getPlayer()) && (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent event) {
        if (!has(event.getPlayer(), Kind.DOWNED)) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY()) {
            // Si può solo cadere e guardarsi intorno.
            Location held = to.clone();
            held.setX(from.getX());
            held.setZ(from.getZ());
            held.setY(Math.min(from.getY(), to.getY()));
            event.setTo(held);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!isRestrained(event.getPlayer()) || event.getPlayer().hasPermission(City.ADMIN)) {
            return;
        }
        String typed = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (!ALLOWED_COMMANDS.contains(typed)) {
            event.setCancelled(true);
            city.send(event.getPlayer(), "restrained-command");
        }
    }
}
