package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.jobs.Job;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

/**
 * Le filiere del villaggio (filiere.yml): certi oggetti li lavora solo chi fa quel mestiere.
 * Il minatore porta il minerale al fabbro, il fabbro i lingotti all'armaiolo, il coltivatore il grano
 * al fornaio, il macellaio la carne all'oste: nessuno può fare tutto da solo.
 */
public final class FiliereModule implements SciroccaModule, Listener {

    private final City city;
    private final JobService jobs;
    private final Map<String, List<String>> craft = new HashMap<>();
    private final Map<String, List<String>> furnace = new HashMap<>();

    public FiliereModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
    }

    @Override
    public String id() {
        return "filiere";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        var config = CitySettings.load(city.plugin(), "filiere.yml").raw();
        load(config.getConfigurationSection("crea"), craft);
        load(config.getConfigurationSection("forno"), furnace);
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        craft.clear();
        furnace.clear();
    }

    private static void load(ConfigurationSection section, Map<String, List<String>> target) {
        target.clear();
        if (section == null) {
            return;
        }
        for (String material : section.getKeys(false)) {
            target.put(material.toUpperCase(java.util.Locale.ROOT), section.getStringList(material));
        }
    }

    /** Vero se il giocatore può lavorare l'oggetto; altrimenti dice quale mestiere serve. */
    private boolean allowed(Player player, Map<String, List<String>> table, ItemStack item) {
        if (item == null || player.hasPermission(City.ADMIN)) {
            return true;
        }
        List<String> trades = table.get(item.getType().name());
        if (trades == null || trades.contains(jobs.of(player.getUniqueId()).id())) {
            return true;
        }
        String need = String.join(", ", trades.stream()
                .map(id -> {
                    Job job = jobs.all().get(id);
                    return job == null ? id : job.name();
                }).toList());
        player.sendActionBar(city.messages().get("work-gate", Placeholder.unparsed("need", need)));
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player && event.getRecipe() != null
                && !allowed(player, craft, event.getRecipe().getResult())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFurnace(InventoryClickEvent event) {
        InventoryType type = event.getInventory().getType();
        if ((type != InventoryType.FURNACE && type != InventoryType.BLAST_FURNACE
                && type != InventoryType.SMOKER)
                || event.getSlotType() != InventoryType.SlotType.RESULT
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!allowed(player, furnace, event.getCurrentItem())) {
            event.setCancelled(true);
        }
    }
}
