package it.adryh.scirocca.core.anticheat;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * Anticheat leggero e prudente: velocita', volo (planare e in salita), raggio dei colpi e autoclick.
 * Le soglie sono larghe di proposito, per non punire chi ha lag: non sostituisce un anticheat completo
 * come Grim, ma ferma i trucchi piu' rozzi. Chi ha il permesso {@code scirocca.anticheat.bypass} e' escluso;
 * chi ha {@code scirocca.anticheat.avvisi} (di serie gli op) vede gli avvisi.
 */
public final class AnticheatModule implements SciroccaModule, Listener {

    private static final String BYPASS = "scirocca.anticheat.bypass";
    private static final String ALERTS = "scirocca.anticheat.avvisi";
    private static final long GRACE_MS = 2500;
    private static final double REACH_LIMIT = 4.6;
    private static final int CLICKS_PER_SECOND = 25;

    private static final class State {
        Location safe;
        long exemptUntil;
        long velocityUntil;
        int hover;
        int ascend;
        double speedBuffer;
        long clickWindow;
        int clicks;
        final Map<String, Double> violations = new HashMap<>();
    }

    private final City city;
    private final Map<UUID, State> states = new HashMap<>();
    private BukkitTask decay;

    public AnticheatModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "anticheat";
    }

    @Override
    public void enable() {
        if (!city.settings().flag("anticheat.attivo")) {
            return;
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        // Ogni minuto ogni infrazione "invecchia".
        decay = Bukkit.getScheduler().runTaskTimer(city.plugin(), () -> states.values().forEach(state ->
                state.violations.replaceAll((check, level) -> Math.max(0, level - 1))), 1200L, 1200L);
    }

    @Override
    public void disable() {
        if (decay != null) {
            decay.cancel();
            decay = null;
        }
        HandlerList.unregisterAll(this);
        states.clear();
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), uuid -> {
            State fresh = new State();
            fresh.exemptUntil = System.currentTimeMillis() + GRACE_MS;
            return fresh;
        });
    }

    private boolean ignored(Player player) {
        GameMode mode = player.getGameMode();
        return mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR || player.hasPermission(BYPASS);
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        State state = state(event.getPlayer());
        state.exemptUntil = System.currentTimeMillis() + GRACE_MS;
        state.hover = 0;
        state.ascend = 0;
        state.speedBuffer = 0;
    }

    @EventHandler
    public void onVelocity(PlayerVelocityEvent event) {
        // Colpi, esplosioni, cariche di vento: per un po' la velocita' non e' sua.
        state(event.getPlayer()).velocityUntil = System.currentTimeMillis() + 3000;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    // ---- movimento ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() != to.getWorld() || ignored(player)) {
            return;
        }
        State state = state(player);
        long now = System.currentTimeMillis();
        boolean free = exempt(player) || now < state.exemptUntil || now < state.velocityUntil;
        boolean supported = supported(to);
        if (supported && !free) {
            state.safe = to.clone();
        }
        if (free) {
            state.hover = 0;
            state.ascend = 0;
            state.speedBuffer = Math.max(0, state.speedBuffer - 1);
            return;
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double dy = to.getY() - from.getY();
        if (city.settings().flag("anticheat.velocita")) {
            checkSpeed(player, state, Math.hypot(dx, dz), to);
        }
        if (city.settings().flag("anticheat.volo")) {
            checkFly(player, state, dy, supported);
        }
    }

    /** Condizioni in cui un movimento fuori dall'ordinario e' normale. */
    private static boolean exempt(Player player) {
        return player.getAllowFlight() || player.isFlying() || player.isGliding() || player.isRiptiding()
                || player.isInsideVehicle() || player.isDead() || player.isSwimming()
                || player.hasPotionEffect(PotionEffectType.LEVITATION)
                || player.hasPotionEffect(PotionEffectType.SLOW_FALLING)
                || player.hasPotionEffect(PotionEffectType.JUMP_BOOST);
    }

    private void checkSpeed(Player player, State state, double horizontal, Location to) {
        double limit = 0.75;
        PotionEffect speed = player.getPotionEffect(PotionEffectType.SPEED);
        if (speed != null) {
            limit *= 1 + 0.25 * (speed.getAmplifier() + 1);
        }
        Material under = to.clone().subtract(0, 0.5, 0).getBlock().getType();
        if (under == Material.ICE || under == Material.PACKED_ICE || under == Material.BLUE_ICE
                || under == Material.FROSTED_ICE) {
            limit *= 2;
        }
        limit = Math.max(limit, player.getWalkSpeed() * 3.75);
        if (horizontal > limit) {
            state.speedBuffer += 1;
            if (state.speedBuffer >= 6) {
                state.speedBuffer = 0;
                flag(player, state, "Velocita", 2, true);
            }
        } else {
            state.speedBuffer = Math.max(0, state.speedBuffer - 0.25);
        }
    }

    private void checkFly(Player player, State state, double dy, boolean supported) {
        if (supported) {
            state.hover = 0;
            state.ascend = 0;
            return;
        }
        // In aria aperta, senza niente attorno: un salto dura una decina di movimenti, non di piu'.
        state.hover = dy > -0.04 && dy < 0.04 ? state.hover + 1 : 0;
        state.ascend = dy > 0.04 ? state.ascend + 1 : 0;
        if (state.hover > 12) {
            state.hover = 0;
            flag(player, state, "Volo (sospeso)", 3, true);
        } else if (state.ascend > 14) {
            state.ascend = 0;
            flag(player, state, "Volo (salita)", 3, true);
        }
    }

    /** Vero se c'e' qualcosa (blocco, acqua, rampicante...) nei 27 blocchi attorno ai piedi. */
    private static boolean supported(Location at) {
        int x = at.getBlockX();
        int y = at.getBlockY();
        int z = at.getBlockZ();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (!at.getWorld().getBlockAt(x + dx, y + dy, z + dz).getType().isAir()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- combattimento ----

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || !city.settings().flag("anticheat.raggio") || ignored(player)
                || event.getCause() != EntityDamageByEntityEvent.DamageCause.ENTITY_ATTACK) {
            return;
        }
        BoundingBox box = target.getBoundingBox();
        Vector eye = player.getEyeLocation().toVector();
        double cx = Math.max(box.getMinX(), Math.min(eye.getX(), box.getMaxX()));
        double cy = Math.max(box.getMinY(), Math.min(eye.getY(), box.getMaxY()));
        double cz = Math.max(box.getMinZ(), Math.min(eye.getZ(), box.getMaxZ()));
        double distance = eye.distance(new Vector(cx, cy, cz));
        if (distance > REACH_LIMIT) {
            event.setCancelled(true);
            flag(player, state(player), "Raggio", 2, false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (!city.settings().flag("anticheat.autoclick") || ignored(player)) {
            return;
        }
        State state = state(player);
        long now = System.currentTimeMillis();
        if (now - state.clickWindow >= 1000) {
            state.clickWindow = now;
            state.clicks = 0;
        }
        if (++state.clicks == CLICKS_PER_SECOND) {
            flag(player, state, "Autoclick", 2, false);
        }
    }

    // ---- infrazioni ----

    private void flag(Player player, State state, String check, int weight, boolean setback) {
        double level = state.violations.merge(check, (double) weight, Double::sum);
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            if (!player.isOnline()) {
                return;
            }
            if (setback && state.safe != null) {
                player.teleport(state.safe);
            }
            if (city.settings().flag("anticheat.avvisi")) {
                Component alert = Component.text("[AC] " + player.getName() + ": " + check + " (livello "
                        + Math.round(level) + ", ping " + player.getPing() + ")");
                Bukkit.getOnlinePlayers().stream().filter(p -> p.hasPermission(ALERTS)).forEach(p -> p.sendMessage(alert));
                city.plugin().getLogger().info("[AC] " + player.getName() + " " + check + " " + Math.round(level));
            }
            int kick = city.settings().number("anticheat.espelli-livello");
            if (kick > 0 && level >= kick) {
                state.violations.put(check, 0.0);
                player.kick(Component.text("Espulso dall'anticheat: " + check));
            }
        });
    }
}
