package it.adryh.scirocca.economy;

import it.adryh.scirocca.api.bank.Money;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Listino e andamento dei prezzi, salvati in market.yml. Si usa solo dal thread principale. */
final class MarketBoard {

    record Listing(long baseCents, double elasticity) {
    }

    private final JavaPlugin plugin;
    private final File stateFile;
    private final double floor;
    private final Map<Material, Listing> listings = new LinkedHashMap<>();
    private final Map<Material, Double> multipliers = new LinkedHashMap<>();

    MarketBoard(JavaPlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "market.yml");
        this.floor = Math.max(0.01, Math.min(1.0, plugin.getConfig().getDouble("price-floor", 0.2)));
        load();
    }

    private void load() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("commodities");
        if (section == null) {
            plugin.getLogger().warning("Nessuna merce in config.yml (sezione 'commodities').");
            return;
        }
        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            OptionalLong base = Money.parse(section.getString(key + ".base"));
            double elasticity = section.getDouble(key + ".elasticity", 0.002);
            if (material == null || base.isEmpty() || base.getAsLong() <= 0 || elasticity < 0) {
                plugin.getLogger().warning("Merce ignorata, configurazione non valida: " + key);
                continue;
            }
            listings.put(material, new Listing(base.getAsLong(), elasticity));
            double saved = state.getDouble(material.name(), 1.0);
            multipliers.put(material, Math.max(floor, Math.min(1.0, saved)));
        }
    }

    Map<Material, Listing> listings() {
        return Collections.unmodifiableMap(listings);
    }

    double multiplier(Material material) {
        return multipliers.getOrDefault(material, 1.0);
    }

    PriceCurve.Quote quote(Material material, int units) {
        Listing listing = listings.get(material);
        return PriceCurve.sell(listing.baseCents(), multiplier(material), units, listing.elasticity(), floor);
    }

    /** Sposta il moltiplicatore di {@code delta}, restando tra il minimo e il prezzo base. */
    void shift(Material material, double delta) {
        multipliers.computeIfPresent(material,
                (key, value) -> Math.max(floor, Math.min(1.0, value + delta)));
    }

    void recover(double rate) {
        multipliers.replaceAll((material, value) -> PriceCurve.recover(value, rate));
    }

    void save() {
        YamlConfiguration state = new YamlConfiguration();
        multipliers.forEach((material, value) -> state.set(material.name(), value));
        try {
            state.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Impossibile salvare market.yml", e);
        }
    }
}
