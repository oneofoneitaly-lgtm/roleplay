package it.adryh.scirocca.core.city;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * I personaggi: nome, cognome, età e sesso scelti dal giocatore con /identita.
 * Un solo archivio condiviso (identita-dati.yml): la chat e i documenti leggono da qui.
 */
public final class Identities {

    /** Un personaggio. {@code sex} vale "M" o "F". */
    public record Identity(String name, String surname, int age, String sex, long created) {
        public String full() {
            return name + " " + surname;
        }

        public String sexLabel() {
            return "F".equals(sex) ? "Femmina" : "Maschio";
        }
    }

    private static final Map<UUID, Identity> DATA = new ConcurrentHashMap<>();
    private static File file;

    private Identities() {
    }

    public static synchronized void init(File target) {
        file = target;
        DATA.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(target).getConfigurationSection("identita");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) {
                continue;
            }
            try {
                DATA.put(UUID.fromString(key), new Identity(s.getString("nome", ""), s.getString("cognome", ""),
                        s.getInt("eta"), s.getString("sesso", "M"), s.getLong("creato")));
            } catch (IllegalArgumentException ignored) {
                // voce rovinata: la saltiamo
            }
        }
    }

    public static Identity of(UUID uuid) {
        return DATA.get(uuid);
    }

    /** "Nome Cognome", oppure null se il giocatore non ha ancora creato il personaggio. */
    public static String fullName(UUID uuid) {
        Identity identity = DATA.get(uuid);
        return identity == null ? null : identity.full();
    }

    public static void set(UUID uuid, Identity identity) {
        DATA.put(uuid, identity);
        save();
    }

    public static boolean remove(UUID uuid) {
        boolean had = DATA.remove(uuid) != null;
        if (had) {
            save();
        }
        return had;
    }

    /** Vero se un altro giocatore usa già lo stesso nome e cognome. */
    public static boolean taken(String full, UUID except) {
        String wanted = full.toLowerCase(Locale.ROOT);
        for (Map.Entry<UUID, Identity> entry : DATA.entrySet()) {
            if (!entry.getKey().equals(except) && entry.getValue().full().toLowerCase(Locale.ROOT).equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    private static synchronized void save() {
        if (file == null) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        DATA.forEach((uuid, identity) -> {
            String path = "identita." + uuid + ".";
            yaml.set(path + "nome", identity.name());
            yaml.set(path + "cognome", identity.surname());
            yaml.set(path + "eta", identity.age());
            yaml.set(path + "sesso", identity.sex());
            yaml.set(path + "creato", identity.created());
        });
        try {
            yaml.save(file);
        } catch (IOException exception) {
            System.err.println("Impossibile salvare identita-dati.yml: " + exception.getMessage());
        }
    }
}
