package it.adryh.scirocca.core.jobs;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Places;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.key.Key;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Gli NPC dei mestieri: tanti manichini fermi nei punti scelti dallo staff, tasto destro per il
 * menu dei lavori liberi. Non vengono salvati nel mondo: ricompaiono da luoghi.yml.
 */
final class JobNpcs implements Listener {

    private static final long TICKS = 10;

    private final City city;
    private final Places places;
    private final Consumer<Player> onUse;
    private final NamespacedKey key;
    private final Map<String, Mannequin> npcs = new HashMap<>();
    private BukkitTask task;

    JobNpcs(City city, Places places, Consumer<Player> onUse) {
        this.city = city;
        this.places = places;
        this.onUse = onUse;
        this.key = new NamespacedKey(city.plugin(), "job_npc");
    }

    void start() {
        task = city.plugin().getServer().getScheduler().runTaskTimer(city.plugin(), this::tick, 20, TICKS);
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        npcs.values().forEach(Entity::remove);
        npcs.clear();
    }

    void place(Location location) {
        int index = 0;
        List<String> used = places.names(Places.JOB_NPC);
        while (used.contains(Places.JOB_NPC + index)) {
            index++;
        }
        Location spot = location.clone();
        spot.setPitch(0);
        places.set(Places.JOB_NPC + index, spot);
        tick();
    }

    /** Toglie l'NPC piu' vicino (entro 6 blocchi). Vero se ne ha tolto uno. */
    boolean removeNearest(Location from) {
        String best = null;
        double bestDistance = City.REACH * City.REACH;
        for (String name : places.names(Places.JOB_NPC)) {
            Location spot = places.get(name).orElse(null);
            if (spot != null && spot.getWorld().equals(from.getWorld())
                    && spot.distanceSquared(from) <= bestDistance) {
                bestDistance = spot.distanceSquared(from);
                best = name;
            }
        }
        if (best == null) {
            return false;
        }
        places.remove(best);
        Mannequin npc = npcs.remove(best);
        if (npc != null) {
            npc.remove();
        }
        return true;
    }

    boolean isNear(Player player) {
        return places.names(Places.JOB_NPC).stream()
                .anyMatch(name -> places.isNear(player.getLocation(), name, City.REACH));
    }

    private void tick() {
        List<String> names = places.names(Places.JOB_NPC);
        npcs.entrySet().removeIf(entry -> {
            if (!names.contains(entry.getKey())) {
                entry.getValue().remove();
                return true;
            }
            return false;
        });
        for (String name : names) {
            Mannequin current = npcs.get(name);
            if (current != null && current.isValid()) {
                continue;
            }
            Location spot = places.get(name).orElse(null);
            if (spot == null) {
                continue;
            }
            World world = spot.getWorld();
            if (world.isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4)) {
                npcs.put(name, world.spawn(spot, Mannequin.class, this::dress));
            }
        }
    }

    private void dress(Mannequin mannequin) {
        mannequin.setPersistent(false);
        mannequin.setImmovable(true);
        mannequin.setInvulnerable(true);
        mannequin.setGravity(false);
        mannequin.customName(city.messages().get("job-npc-name"));
        mannequin.setCustomNameVisible(true);
        mannequin.setDescription(city.messages().get("job-npc-description"));
        mannequin.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        if (city.theme().iconsEnabled()) {
            mannequin.setProfile(ResolvableProfile.resolvableProfile()
                    .skinPatch(skin -> skin.body(Key.key("scirocca", "entity/contatto")))
                    .build());
        }
    }

    private boolean isJobNpc(Entity entity) {
        return entity.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!isJobNpc(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            onUse.accept(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (isJobNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }
}
