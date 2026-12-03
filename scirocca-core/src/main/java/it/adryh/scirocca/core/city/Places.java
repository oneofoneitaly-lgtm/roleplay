package it.adryh.scirocca.core.city;

import java.io.File;
import java.io.IOException;
import java.util.Optional;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Luoghi impostati dallo staff (prigione, armeria, contatto delle gang), salvati in luoghi.yml. */
public final class Places {

    public static final String JAIL = "prigione";
    public static final String JAIL_EXIT = "uscita";
    public static final String ARMORY = "armeria";
    public static final String GANG_NPC = "gang-npc";
    public static final String JOB_NPC = "lavoro-npc-";

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration values;

    public Places(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "luoghi.yml");
        this.values = YamlConfiguration.loadConfiguration(file);
    }

    public Optional<Location> get(String name) {
        try {
            return Optional.ofNullable(values.getLocation(name));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Luogo non leggibile (mondo mancante?): " + name, e);
            return Optional.empty();
        }
    }

    /** I nomi che iniziano con il prefisso, per i luoghi multipli come gli NPC dei lavori. */
    public java.util.List<String> names(String prefix) {
        return values.getKeys(false).stream().filter(name -> name.startsWith(prefix)).sorted().toList();
    }

    public void set(String name, Location location) {
        values.set(name, location);
        save();
    }

    public void remove(String name) {
        values.set(name, null);
        save();
    }

    private void save() {
        try {
            values.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Impossibile salvare luoghi.yml", e);
        }
    }

    public boolean isNear(Location position, String name, double radius) {
        return get(name)
                .filter(place -> place.getWorld().equals(position.getWorld())
                        && place.distanceSquared(position) <= radius * radius)
                .isPresent();
    }
}
