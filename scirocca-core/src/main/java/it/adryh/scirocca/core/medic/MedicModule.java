package it.adryh.scirocca.core.medic;

import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Items;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.jobs.JobService;
import it.adryh.scirocca.core.jobs.Restraints;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

/** Chi subirebbe un colpo mortale resta a terra e può essere rianimato da un medico in servizio. */
public final class MedicModule implements SciroccaModule, Listener, InspectionProvider {

    private static final String PROVIDER_ID = "scirocca:medic";

    private final City city;
    private final JobService jobs;
    private final Restraints restraints;
    /** Persone a terra con l'istante in cui muoiono. */
    private final Map<UUID, Long> downed = new HashMap<>();
    private final Map<UUID, Long> lastHeal = new HashMap<>();
    private BukkitTask ticker;

    public MedicModule(City city, JobService jobs, Restraints restraints) {
        this.city = city;
        this.jobs = jobs;
        this.restraints = restraints;
    }

    @Override
    public String id() {
        return "soccorso";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.interactions().registerProvider(PROVIDER_ID, 80, this);
        city.bind("arrenditi", new PlayerCommand(city, (player, args) -> {
            if (downed.containsKey(player.getUniqueId())) {
                die(player);
            } else {
                city.send(player, "surrender-none");
            }
        }));
        ticker = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 20, 20);
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        city.interactions().unregisterProvider(PROVIDER_ID);
        city.unbind("arrenditi");
        for (UUID uuid : Set.copyOf(downed.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                restraints.remove(player, Restraints.Kind.DOWNED);
            }
        }
        downed.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        // Il vuoto e /kill uccidono sempre.
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID
                || event.getCause() == EntityDamageEvent.DamageCause.KILL) {
            return;
        }
        if (downed.containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (player.getHealth() - event.getFinalDamage() > 0 || holdsTotem(player)
                || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)) {
            return;
        }
        List<Player> medics = jobs.onDuty(JobService.MEDIC).stream()
                .filter(medic -> !medic.equals(player))
                .toList();
        if (medics.isEmpty() && city.settings().flag("soccorso.solo-con-medici-in-servizio")) {
            return;
        }
        event.setCancelled(true);
        knockDown(player, medics);
    }

    private static boolean holdsTotem(Player player) {
        PlayerInventory inventory = player.getInventory();
        return inventory.getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || inventory.getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
    }

    private void knockDown(Player player, List<Player> medics) {
        long seconds = Math.max(10, city.settings().number("soccorso.secondi-a-terra"));
        downed.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000);
        player.setHealth(Math.min(2, maxHealth(player)));
        player.setFireTicks(0);
        restraints.add(player, Restraints.Kind.DOWNED);
        city.send(player, "downed");
        Location at = player.getLocation();
        medics.forEach(medic -> {
            city.send(medic, "downed-alert", Placeholder.unparsed("player", player.getName()),
                    Placeholder.unparsed("position",
                            at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ()));
            if (medic.getWorld().equals(at.getWorld())) {
                medic.setCompassTarget(at);
            }
            medic.playSound(medic.getLocation(), "minecraft:block.bell.use", 0.8f, 1.8f);
        });
    }

    private void die(Player player) {
        downed.remove(player.getUniqueId());
        restraints.remove(player, Restraints.Kind.DOWNED);
        player.setHealth(0);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> entry : List.copyOf(downed.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                downed.remove(entry.getKey());
            } else if (entry.getValue() <= now) {
                die(player);
            } else {
                player.sendActionBar(city.messages().chat("downed-countdown", Placeholder.unparsed(
                        "seconds", Long.toString((entry.getValue() - now) / 1000 + 1))));
            }
        }
    }

    // ---- cure ----

    private void treat(Player medic, Player patient) {
        if (!jobs.isOnDuty(medic, JobService.MEDIC) || restraints.isRestrained(medic)) {
            city.send(medic, "duty-required");
            return;
        }
        if (medic.equals(patient) || !City.near(medic, patient)) {
            city.send(medic, "target-too-far");
            return;
        }
        if (!city.items().carries(medic, Items.MEDKIT)) {
            city.send(medic, "medkit-missing");
            return;
        }
        double maximum = maxHealth(patient);
        if (downed.remove(patient.getUniqueId()) != null) {
            restraints.remove(patient, Restraints.Kind.DOWNED);
            patient.setHealth(Math.max(1, Math.min(maximum,
                    city.settings().number("soccorso.vita-dopo-rianimazione"))));
            city.send(patient, "revived", Placeholder.unparsed("player", medic.getName()));
            city.send(medic, "revive-done", Placeholder.unparsed("player", patient.getName()));
        } else {
            if (patient.getHealth() >= maximum) {
                city.send(medic, "heal-healthy");
                return;
            }
            long now = System.currentTimeMillis();
            long wait = city.settings().number("soccorso.attesa-cura-secondi") * 1000L;
            if (now - lastHeal.getOrDefault(patient.getUniqueId(), 0L) < wait) {
                city.send(medic, "heal-wait");
                return;
            }
            lastHeal.put(patient.getUniqueId(), now);
            patient.setHealth(Math.min(maximum, patient.getHealth() + city.settings().number("soccorso.cura")));
            city.send(patient, "healed", Placeholder.unparsed("player", medic.getName()));
            city.send(medic, "heal-done", Placeholder.unparsed("player", patient.getName()));
        }
        patient.getWorld().playSound(patient.getLocation(), "minecraft:block.brewing_stand.brew", 1f, 1.3f);
    }

    private static double maxHealth(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        return attribute == null ? 20 : attribute.getValue();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUseMedkit(PlayerInteractEntityEvent event) {
        Player medic = event.getPlayer();
        if (event.getHand() == EquipmentSlot.HAND
                && event.getRightClicked() instanceof Player patient
                && city.items().is(medic.getInventory().getItemInMainHand(), Items.MEDKIT)) {
            event.setCancelled(true);
            treat(medic, patient);
        }
    }

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (!(target instanceof InspectionTarget.OfEntity(var entity))
                || !(entity instanceof Player patient) || patient.equals(viewer)
                || !jobs.isOnDuty(viewer, JobService.MEDIC)) {
            return;
        }
        boolean down = downed.containsKey(patient.getUniqueId());
        if (down || patient.getHealth() < maxHealth(patient)) {
            card.action(city.messages().get(down ? "menu-revive" : "menu-heal"), menu -> {
                menu.close();
                treat(viewer, patient);
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // Disconnettersi da terra equivale ad arrendersi.
        if (downed.containsKey(event.getPlayer().getUniqueId())) {
            die(event.getPlayer());
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        downed.remove(player.getUniqueId());
        restraints.remove(player, Restraints.Kind.DOWNED);
        restraints.remove(player, Restraints.Kind.CUFFED);
    }
}
