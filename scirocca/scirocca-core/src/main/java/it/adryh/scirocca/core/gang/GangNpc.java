package it.adryh.scirocca.core.gang;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Places;
import java.util.Comparator;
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
 * Il contatto delle gang: un manichino fermo nel punto scelto dallo staff. Non viene salvato
 * nel mondo: ricompare quando la zona è caricata, quindi non può duplicarsi.
 */
final class GangNpc implements Listener {

    private static final long TICKS = 10;
    private static final double LOOK_RADIUS = 6;

    private final City city;
    private final Places places;
    private final Consumer<Player> onUse;
    private final NamespacedKey key;
    private Mannequin npc;
    private BukkitTask task;

    GangNpc(City city, Places places, Consumer<Player> onUse) {
        this.city = city;
        this.places = places;
        this.onUse = onUse;
        this.key = new NamespacedKey(city.plugin(), "gang_npc");
    }

    void start() {
        task = city.plugin().getServer().getScheduler()
                .runTaskTimer(city.plugin(), this::tick, 20, TICKS);
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        despawn();
    }

    boolean isPlaced() {
        return places.get(Places.GANG_NPC).isPresent();
    }

    void place(Location location) {
        Location spot = location.clone();
        spot.setPitch(0);
        places.set(Places.GANG_NPC, spot);
        despawn();
        tick();
    }

    void remove() {
        places.remove(Places.GANG_NPC);
        despawn();
    }

    /** Vero se il giocatore è ancora davanti al contatto (i menu valgono solo lì). */
    boolean isNear(Player player) {
        return places.isNear(player.getLocation(), Places.GANG_NPC, City.REACH);
    }

    private void despawn() {
        if (npc != null) {
            npc.remove();
            npc = null;
        }
    }

    private void tick() {
        Location spot = places.get(Places.GANG_NPC).orElse(null);
        if (spot == null) {
            despawn();
            return;
        }
        if (npc != null && npc.isValid()) {
            lookAround(spot);
            return;
        }
        World world = spot.getWorld();
        if (world.isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4)) {
            despawn();
            npc = world.spawn(spot, Mannequin.class, this::dress);
        }
    }

    private void dress(Mannequin mannequin) {
        mannequin.setPersistent(false);
        mannequin.setImmovable(true);
        mannequin.setInvulnerable(true);
        mannequin.setGravity(false);
        mannequin.customName(city.messages().get("gang-npc-name"));
        mannequin.setCustomNameVisible(true);
        mannequin.setDescription(city.messages().get("gang-npc-description"));
        mannequin.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        if (city.theme().iconsEnabled()) {
            // La skin è nella resource pack: assets/scirocca/textures/entity/contatto.png
            mannequin.setProfile(ResolvableProfile.resolvableProfile()
                    .skinPatch(skin -> skin.body(Key.key("scirocca", "entity/contatto")))
                    .build());
        }
    }

    /** Gira la testa verso chi si avvicina. */
    private void lookAround(Location home) {
        Location eyes = npc.getEyeLocation();
        npc.getWorld().getPlayers().stream()
                .filter(player -> player.getLocation().distanceSquared(home) <= LOOK_RADIUS * LOOK_RADIUS)
                .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(home)))
                .ifPresentOrElse(player -> {
                    Location aim = eyes.clone().setDirection(
                            player.getEyeLocation().toVector().subtract(eyes.toVector()));
                    npc.setRotation(aim.getYaw(), aim.getPitch());
                }, () -> npc.setRotation(home.getYaw(), 0));
    }

    private boolean isContact(Entity entity) {
        return entity.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!isContact(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            onUse.accept(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (isContact(event.getEntity())) {
            event.setCancelled(true);
        }
    }
}
