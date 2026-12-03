package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.bank.Money;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** citta.yml e lavori.yml, con i valori del jar come riserva per le chiavi mancanti. */
public final class CitySettings {

    private final YamlConfiguration values;

    private CitySettings(YamlConfiguration values) {
        this.values = values;
    }

    public static CitySettings load(JavaPlugin plugin) {
        return load(plugin, "citta.yml");
    }

    /** Un altro file di impostazioni con le stesse regole. */
    public static CitySettings load(JavaPlugin plugin, String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration values = YamlConfiguration.loadConfiguration(file);
        try (InputStream bundled = plugin.getResource(name)) {
            if (bundled != null) {
                try (Reader reader = new InputStreamReader(bundled, StandardCharsets.UTF_8)) {
                    values.setDefaults(YamlConfiguration.loadConfiguration(reader));
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Impossibile leggere " + name + " predefinito", e);
        }
        return new CitySettings(values);
    }

    // Le letture non passano un valore di riserva: così vale quello del jar.

    public YamlConfiguration raw() {
        return values;
    }

    public int number(String path) {
        return values.getInt(path);
    }

    public boolean flag(String path) {
        return values.getBoolean(path);
    }

    public String text(String path) {
        String value = values.getString(path);
        return value == null ? "" : value;
    }

    /** Importo in centesimi; zero se scritto male. */
    public long cents(String path) {
        return Money.parse(text(path)).orElse(0);
    }
}
