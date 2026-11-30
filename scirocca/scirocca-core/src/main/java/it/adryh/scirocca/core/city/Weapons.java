package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.bank.Money;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Consegna delle armi di WeaponMechanics tramite il suo comando da console. */
public final class Weapons {

    /** Solo lettere, numeri, trattini: il titolo finisce dentro un comando da console. */
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_-]{1,48}");

    /** {@code model} è il custom model data dell'arma, 0 se sconosciuto: serve per l'icona. */
    public record Offer(String weapon, String name, long priceCents, int model) {
    }

    /** Per quanto tempo si riusa l'elenco letto dai file (evita di rileggerli a ogni tasto). */
    private static final long CACHE_MILLIS = 30_000;
    private static final long FALLBACK_PRICE_CENTS = 150_000;

    /** Dove WeaponMechanics scrive il nome dell'arma sull'oggetto. */
    private static final NamespacedKey TITLE = new NamespacedKey("weaponmechanics", "weapon-title");

    private static List<String> detected = List.of();
    private static long detectedAt;

    private Weapons() {
    }

    /**
     * Le armi in vendita: quelle scritte in citta.yml, scartando le voci sbagliate. Se la lista
     * è vuota si usano tutte le armi trovate nella cartella di WeaponMechanics.
     */
    public static List<Offer> offers(City city, String path) {
        List<Map<?, ?>> configured = city.settings().raw().getMapList(path);
        if (configured.isEmpty()) {
            long price = Money.parse(city.settings().text("armi.prezzo-predefinito"))
                    .orElse(FALLBACK_PRICE_CENTS);
            return detected().stream()
                    .map(weapon -> new Offer(weapon, weapon.replace('_', ' '), price, 0))
                    .toList();
        }
        List<Offer> offers = new ArrayList<>();
        for (Map<?, ?> entry : configured) {
            Object weapon = entry.get("arma");
            if (weapon == null || !isSafe(weapon.toString())) {
                continue;
            }
            Object name = entry.get("nome");
            Object price = entry.get("prezzo");
            Object model = entry.get("modello");
            offers.add(new Offer(weapon.toString(), name == null ? weapon.toString() : name.toString(),
                    price == null ? 0 : Money.parse(price.toString()).orElse(0),
                    model instanceof Number number ? number.intValue() : 0));
        }
        return offers;
    }

    public static Optional<Offer> find(List<Offer> offers, String weapon) {
        return offers.stream().filter(offer -> offer.weapon().equalsIgnoreCase(weapon)).findFirst();
    }

    public static boolean isSafe(String value) {
        return SAFE.matcher(value).matches();
    }

    private static List<String> detected() {
        long now = System.currentTimeMillis();
        if (now - detectedAt >= CACHE_MILLIS) {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("WeaponMechanics");
            detected = plugin == null
                    ? List.of()
                    : scan(new File(plugin.getDataFolder(), "weapons"));
            detectedAt = now;
        }
        return detected;
    }

    /** I titoli delle armi nei file .yml di una cartella e delle sue sottocartelle. */
    static List<String> scan(File folder) {
        Set<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        collect(folder, found, 0);
        return List.copyOf(found);
    }

    private static void collect(File folder, Set<String> found, int depth) {
        File[] files = folder.listFiles();
        if (files == null || depth > 4) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                collect(file, found, depth + 1);
            } else if (file.getName().endsWith(".yml")) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                for (String key : yaml.getKeys(false)) {
                    // Un'arma ha almeno una di queste sezioni; il resto sono file di supporto.
                    boolean weapon = yaml.isConfigurationSection(key + ".Shoot")
                            || yaml.isConfigurationSection(key + ".Info")
                            || yaml.isConfigurationSection(key + ".Projectile");
                    if (weapon && isSafe(key)) {
                        found.add(key);
                    }
                }
            }
        }
    }

    /** Fa rileggere subito l'elenco, dopo aver aggiunto armi. */
    static void forget() {
        detectedAt = 0;
    }

    /** Vero se il file dell'arma è nella cartella di WeaponMechanics. */
    public static boolean installed(String weapon) {
        return detected().stream().anyMatch(found -> found.equalsIgnoreCase(weapon));
    }

    public static boolean available() {
        return Bukkit.getPluginManager().isPluginEnabled("WeaponMechanics");
    }

    /** Le armi dell'elenco di cui manca il file. */
    public static List<String> missing(List<String> weapons) {
        return weapons.stream().filter(weapon -> !installed(weapon)).toList();
    }

    private static int carried(Player player, String weapon) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            ItemMeta meta = item == null ? null : item.getItemMeta();
            if (meta != null && weapon.equalsIgnoreCase(
                    meta.getPersistentDataContainer().get(TITLE, PersistentDataType.STRING))) {
                count += item.getAmount();
            }
        }
        return count;
    }

    /** Vero se l'arma è stata consegnata. */
    public static boolean give(City city, Player player, Offer offer) {
        // I nomi dei giocatori con spazi (client non Java) romperebbero il comando.
        if (!available() || player.getName().contains(" ")) {
            return false;
        }
        String command = city.settings().text("armi.comando")
                .replace("%giocatore%", player.getName())
                .replace("%arma%", offer.weapon());
        // Con il comando di WeaponMechanics si controlla che l'arma sia arrivata davvero: il
        // comando risulta eseguito anche quando WeaponMechanics la rifiuta.
        boolean verify = command.startsWith("wm ") || command.startsWith("weaponmechanics ");
        int before = verify ? carried(player, offer.weapon()) : 0;
        boolean ran = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        if (ran && verify && carried(player, offer.weapon()) <= before) {
            city.plugin().getLogger().warning("Arma non consegnata a " + player.getName()
                    + " con il comando: " + command + ". Controlla gli errori di WeaponMechanics "
                    + "all'avvio o dopo /wm reload.");
            return false;
        }
        return ran;
    }
}
