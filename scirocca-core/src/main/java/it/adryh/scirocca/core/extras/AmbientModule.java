package it.adryh.scirocca.core.extras;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.SoundStop;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Suoni d'ambiente (servono i suoni della resource pack, generati da tools/suoni.py): nella foresta, mentre cammini, si
 * sente una camminata sul sentiero; ogni 6-7 minuti circa, sempre in foresta, un lupo ulula in lontananza. I passi sui
 * blocchi (pietra, erba, neve, sabbia, legno) invece sostituiscono quelli di Minecraft direttamente nel pack.
 */
public final class AmbientModule implements SciroccaModule, Listener {

    private static final Key FOREST = Key.key("scirocca", "ambient.foresta");
    private static final Key WOLF = Key.key("scirocca", "ambient.lupo");
    private static final long FOREST_CLIP_MILLIS = 31_000L;
    private static final Set<String> FOREST_BIOMES = Set.of("forest", "flower_forest", "birch_forest",
            "old_growth_birch_forest", "dark_forest", "taiga", "snowy_taiga", "old_growth_pine_taiga",
            "old_growth_spruce_taiga", "jungle", "sparse_jungle", "bamboo_jungle", "grove", "pale_garden");

    private static final class State {
        Location last;
        long playingUntil;
        int still;
        long nextWolf;
    }

    private final City city;
    private final Map<UUID, State> states = new HashMap<>();
    private BukkitTask task;

    public AmbientModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "ambiente";
    }

    @Override
    public void enable() {
        if (!city.settings().raw().getBoolean("suoni.ambiente")) {
            return;
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 40L, 20L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.stopSound(SoundStop.named(FOREST));
        }
        states.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    private long wolfDelay() {
        var raw = city.settings().raw();
        int min = Math.max(1, raw.getInt("suoni.lupo-min-minuti"));
        int max = Math.max(min, raw.getInt("suoni.lupo-max-minuti"));
        return (min * 60_000L) + ThreadLocalRandom.current().nextLong((max - min) * 60_000L + 1);
    }

    private static boolean inForest(Player player) {
        return FOREST_BIOMES.contains(player.getLocation().getBlock().getBiome().getKey().getKey());
    }

    private void tick() {
        long now = System.currentTimeMillis();
        var raw = city.settings().raw();
        float forestVolume = (float) raw.getDouble("suoni.foresta-volume");
        float wolfVolume = (float) raw.getDouble("suoni.lupo-volume");
        for (Player player : Bukkit.getOnlinePlayers()) {
            State s = states.computeIfAbsent(player.getUniqueId(), k -> {
                State fresh = new State();
                fresh.nextWolf = System.currentTimeMillis() + wolfDelay();
                return fresh;
            });
            Location here = player.getLocation();
            boolean moving = false;
            if (s.last != null && s.last.getWorld() == here.getWorld()) {
                double d = Math.hypot(here.getX() - s.last.getX(), here.getZ() - s.last.getZ());
                moving = d > 0.6 && player.isOnGround() && !player.isInsideVehicle();
            }
            s.last = here;
            boolean forest = !player.isDead() && inForest(player);
            // Camminata nel bosco: parte quando cammini, si ferma se resti fermo o esci dalla foresta.
            s.still = moving ? 0 : s.still + 1;
            if (forest && moving) {
                if (now >= s.playingUntil) {
                    player.playSound(Sound.sound(FOREST, Sound.Source.AMBIENT, forestVolume, 1f), Sound.Emitter.self());
                    s.playingUntil = now + FOREST_CLIP_MILLIS;
                }
            } else if (s.playingUntil > 0 && (!forest || s.still >= 3)) {
                player.stopSound(SoundStop.named(FOREST));
                s.playingUntil = 0;
            }
            // Il lupo: ogni 6-7 minuti, solo in foresta, da lontano.
            if (now >= s.nextWolf) {
                if (forest) {
                    double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    double dist = 35 + ThreadLocalRandom.current().nextDouble(25);
                    Location far = here.clone().add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist);
                    player.playSound(far, WOLF.asString(), SoundCategory.AMBIENT, wolfVolume, 1f);
                    s.nextWolf = now + wolfDelay();
                } else {
                    s.nextWolf = now + 30_000L;
                }
            }
        }
    }
}
