package it.adryh.scirocca.core.world;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Ologrammi fissi (TextDisplay) in maiuscoletto, piazzati solo dallo staff dove e come vuole. Le righe
 * sono MiniMessage; una riga "@casa:ID" viene riempita da un fornitore registrato da un altro modulo
 * (le case libere/occupate).
 */
public final class HologramModule implements SciroccaModule, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String USAGE = "/ologramma crea <id> [testo] | preset [nome] [id] | riga <id> aggiungi <testo> | "
            + "riga <id> <n> <testo> | togli <id> <n> | sposta <id> | ruota <id> [gradi] | muovi <id> <dx> <dy> <dz> | scala <id> <n> | "
            + "rimuovi <id> | lista | vicino | ricarica";

    private final City city;
    private final Map<String, Holo> holos = new LinkedHashMap<>();
    private final Map<String, Function<String, List<String>>> providers = new HashMap<>();
    private CitySettings presets;
    private BukkitTask task;

    private static final class Holo {
        final String id;
        String world;
        double x;
        double y;
        double z;
        double scale = 1.0;
        /** Rotazione fissa (gradi): il testo resta fermo e si legge dal lato verso cui e' rivolto. */
        float yaw;
        final List<String> lines = new ArrayList<>();
        UUID entity;
        String shown;

        Holo(String id, Location at) {
            this.id = id;
            this.world = at.getWorld().getName();
            this.x = at.getX();
            this.y = at.getY();
            this.z = at.getZ();
        }
    }

    public HologramModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "ologrammi";
    }

    /** Un altro modulo fornisce le righe di "@prefisso:argomento". */
    public void register(String prefix, Function<String, List<String>> provider) {
        providers.put(prefix, provider);
    }

    /** Riscrive subito i testi (per esempio dopo un affitto). */
    public void refresh() {
        tick();
    }

    @Override
    public void enable() {
        presets = CitySettings.load(city.plugin(), "ologrammi-preset.yml");
        load();
        city.bind("ologramma", this);
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 40L, 100L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Holo holo : holos.values()) {
            removeEntity(holo);
        }
        holos.clear();
        city.unbind("ologramma");
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "ologrammi.yml");
    }

    private void load() {
        holos.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file()).getConfigurationSection("ologrammi");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            World world = Bukkit.getWorld(section.getString("mondo", "world"));
            Holo holo = new Holo(id, new Location(world != null ? world : Bukkit.getWorlds().get(0),
                    section.getDouble("x"), section.getDouble("y"), section.getDouble("z")));
            holo.world = section.getString("mondo", holo.world);
            holo.scale = section.getDouble("scala", 1.0);
            holo.yaw = (float) section.getDouble("rotazione", 0.0);
            holo.lines.addAll(section.getStringList("righe"));
            holos.put(id, holo);
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Holo holo : holos.values()) {
            String path = "ologrammi." + holo.id + ".";
            yaml.set(path + "mondo", holo.world);
            yaml.set(path + "x", holo.x);
            yaml.set(path + "y", holo.y);
            yaml.set(path + "z", holo.z);
            yaml.set(path + "scala", holo.scale);
            yaml.set(path + "rotazione", holo.yaw);
            yaml.set(path + "righe", holo.lines);
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare ologrammi.yml: " + exception.getMessage());
        }
    }

    // ---- entita' ----

    private List<String> expand(Holo holo) {
        List<String> out = new ArrayList<>();
        for (String line : holo.lines) {
            if (line.startsWith("@")) {
                String spec = line.substring(1);
                int colon = spec.indexOf(':');
                String prefix = colon < 0 ? spec : spec.substring(0, colon);
                String argument = colon < 0 ? "" : spec.substring(colon + 1);
                Function<String, List<String>> provider = providers.get(prefix);
                if (provider != null) {
                    out.addAll(provider.apply(argument));
                }
            } else {
                out.add(line);
            }
        }
        return out;
    }

    private static Component render(List<String> lines) {
        List<Component> parts = new ArrayList<>();
        for (String line : lines) {
            parts.add(MM.deserialize(line));
        }
        return SmallCapsText.of(Component.join(JoinConfiguration.newlines(), parts));
    }

    private void removeEntity(Holo holo) {
        if (holo.entity != null) {
            Entity entity = Bukkit.getEntity(holo.entity);
            if (entity != null) {
                entity.remove();
            }
            holo.entity = null;
        }
        holo.shown = null;
    }

    private void apply(TextDisplay display, Holo holo, String key, List<String> lines) {
        display.text(render(lines));
        display.setRotation(holo.yaw, 0f);
        float s = (float) holo.scale;
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(s, s, s), new AxisAngle4f()));
        holo.shown = key;
    }

    private void tick() {
        for (Holo holo : holos.values()) {
            World world = Bukkit.getWorld(holo.world);
            if (world == null || !world.isChunkLoaded(((int) Math.floor(holo.x)) >> 4, ((int) Math.floor(holo.z)) >> 4)) {
                continue;
            }
            Entity existing = holo.entity == null ? null : Bukkit.getEntity(holo.entity);
            TextDisplay display;
            if (existing instanceof TextDisplay found && found.isValid()) {
                display = found;
            } else {
                display = world.spawn(new Location(world, holo.x, holo.y, holo.z, holo.yaw, 0f), TextDisplay.class, spawned -> {
                    spawned.setPersistent(false);
                    // FIXED: l'ologramma non ruota verso chi guarda, resta fermo dove l'ha messo lo staff.
                    spawned.setBillboard(Display.Billboard.FIXED);
                    spawned.setAlignment(TextDisplay.TextAlignment.CENTER);
                    spawned.setShadowed(true);
                    spawned.setSeeThrough(false);
                    spawned.setDefaultBackground(false);
                    spawned.setBackgroundColor(Color.fromARGB(96, 0, 0, 0));
                    spawned.setLineWidth(260);
                    spawned.setViewRange(0.45f);
                });
                holo.entity = display.getUniqueId();
                holo.shown = null;
            }
            List<String> lines = expand(holo);
            String key = String.join("\n", lines) + "|" + holo.scale + "|" + holo.yaw;
            if (!key.equals(holo.shown)) {
                apply(display, holo, key, lines);
            }
        }
    }

    // ---- comandi ----

    private void info(CommandSender sender, String text) {
        city.send(sender, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender sender, String text) {
        city.send(sender, "role-err", Placeholder.unparsed("msg", text));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            city.send(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            info(sender, USAGE);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "lista" -> {
                if (holos.isEmpty()) {
                    info(sender, "Nessun ologramma.");
                }
                holos.values().forEach(h -> info(sender, h.id + " - " + h.world + " "
                        + Math.round(h.x) + " " + Math.round(h.y) + " " + Math.round(h.z)));
            }
            case "ricarica" -> {
                holos.values().forEach(this::removeEntity);
                presets = CitySettings.load(city.plugin(), "ologrammi-preset.yml");
                load();
                tick();
                info(sender, "Ologrammi ricaricati: " + holos.size() + ".");
            }
            case "vicino" -> {
                if (sender instanceof Player player) {
                    Holo near = nearest(player.getLocation());
                    info(player, near == null ? "Nessun ologramma entro 8 blocchi." : "Il piu' vicino e' " + near.id + ".");
                }
            }
            case "preset" -> preset(sender, args);
            case "crea", "sposta", "rimuovi", "riga", "togli", "muovi", "scala", "ruota" -> edit(sender, sub, args);
            default -> info(sender, USAGE);
        }
        return true;
    }

    private Holo nearest(Location from) {
        Holo best = null;
        double bestDistance = 64;
        for (Holo holo : holos.values()) {
            if (!holo.world.equals(from.getWorld().getName())) {
                continue;
            }
            double d = from.distanceSquared(new Location(from.getWorld(), holo.x, holo.y, holo.z));
            if (d <= bestDistance) {
                bestDistance = d;
                best = holo;
            }
        }
        return best;
    }

    private void preset(CommandSender sender, String[] args) {
        ConfigurationSection section = presets.raw().getConfigurationSection("preset");
        if (args.length < 2 || section == null) {
            info(sender, "Preset: " + (section == null ? "nessuno" : String.join(", ", section.getKeys(false)))
                    + ". Uso: /ologramma preset <nome> [id]");
            return;
        }
        if (!(sender instanceof Player player)) {
            error(sender, "Solo in gioco.");
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        List<String> lines = section.getStringList(name);
        if (lines.isEmpty()) {
            error(sender, "Preset sconosciuto.");
            return;
        }
        String id = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : freeId(name);
        if (holos.containsKey(id)) {
            error(sender, "Esiste gia' un ologramma con questo nome.");
            return;
        }
        Holo holo = new Holo(id, player.getLocation().add(0, 2.2, 0));
        holo.yaw = facing(player);
        holo.lines.addAll(lines);
        holos.put(id, holo);
        save();
        tick();
        info(player, "Ologramma '" + id + "' creato con il preset " + name + ". Spostalo con /ologramma sposta " + id + ".");
    }

    /** Il testo si legge dal lato verso cui e' rivolto: guarda chi lo piazza, quindi gira di 180 gradi. */
    private static float facing(Player player) {
        return normalize(player.getLocation().getYaw() + 180f);
    }

    private static float normalize(float degrees) {
        return ((degrees % 360f) + 360f) % 360f;
    }

    private String freeId(String base) {
        int n = 1;
        while (holos.containsKey(base + n)) {
            n++;
        }
        return base + n;
    }

    private void edit(CommandSender sender, String sub, String[] args) {
        if (!(sender instanceof Player player)) {
            error(sender, "Solo in gioco.");
            return;
        }
        if (args.length < 2) {
            info(player, USAGE);
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        if (sub.equals("crea")) {
            if (holos.containsKey(id)) {
                error(player, "Esiste gia' un ologramma con questo nome.");
                return;
            }
            Holo holo = new Holo(id, player.getLocation().add(0, 2.2, 0));
            holo.yaw = facing(player);
            holo.lines.add(args.length > 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length))
                    : "<gold>Nuovo ologramma");
            holos.put(id, holo);
            save();
            tick();
            info(player, "Ologramma '" + id + "' creato.");
            return;
        }
        Holo holo = holos.get(id);
        if (holo == null) {
            error(player, "Ologramma sconosciuto: " + id);
            return;
        }
        switch (sub) {
            case "rimuovi" -> {
                removeEntity(holo);
                holos.remove(id);
                info(player, "Ologramma rimosso.");
            }
            case "sposta" -> {
                removeEntity(holo);
                Location at = player.getLocation().add(0, 2.2, 0);
                holo.world = at.getWorld().getName();
                holo.x = at.getX();
                holo.y = at.getY();
                holo.z = at.getZ();
                holo.yaw = facing(player);
                info(player, "Spostato qui, rivolto verso di te.");
            }
            case "ruota" -> {
                if (args.length < 3) {
                    holo.yaw = facing(player);
                    info(player, "Rivolto verso di te.");
                } else {
                    try {
                        holo.yaw = normalize(holo.yaw + Float.parseFloat(args[2]));
                        info(player, "Ruotato di " + args[2] + " gradi.");
                    } catch (NumberFormatException exception) {
                        error(player, "Uso: /ologramma ruota <id> [gradi]  (senza gradi: verso di te; 180 = gira dall'altra parte)");
                    }
                }
            }
            case "muovi" -> {
                if (args.length < 5) {
                    error(player, "Uso: /ologramma muovi <id> <dx> <dy> <dz>");
                    return;
                }
                try {
                    removeEntity(holo);
                    holo.x += Double.parseDouble(args[2]);
                    holo.y += Double.parseDouble(args[3]);
                    holo.z += Double.parseDouble(args[4]);
                    info(player, "Spostato.");
                } catch (NumberFormatException exception) {
                    error(player, "Numeri non validi.");
                }
            }
            case "scala" -> {
                try {
                    holo.scale = Math.max(0.3, Math.min(4.0, Double.parseDouble(args[2])));
                    info(player, "Scala " + holo.scale + ".");
                } catch (RuntimeException exception) {
                    error(player, "Uso: /ologramma scala <id> <0.3-4>");
                }
            }
            case "togli" -> {
                try {
                    int n = Integer.parseInt(args[2]);
                    if (n < 1 || n > holo.lines.size()) {
                        error(player, "Riga inesistente (1-" + holo.lines.size() + ").");
                        return;
                    }
                    holo.lines.remove(n - 1);
                    info(player, "Riga tolta.");
                } catch (RuntimeException exception) {
                    error(player, "Uso: /ologramma togli <id> <n>");
                }
            }
            case "riga" -> {
                if (args.length < 4) {
                    error(player, "Uso: riga <id> aggiungi <testo> oppure riga <id> <n> <testo>");
                    return;
                }
                String text = String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length));
                if (args[2].equalsIgnoreCase("aggiungi")) {
                    holo.lines.add(text);
                } else {
                    try {
                        int n = Integer.parseInt(args[2]);
                        if (n < 1 || n > holo.lines.size()) {
                            error(player, "Riga inesistente (1-" + holo.lines.size() + ").");
                            return;
                        }
                        holo.lines.set(n - 1, text);
                    } catch (NumberFormatException exception) {
                        error(player, "Numero di riga non valido.");
                        return;
                    }
                }
                info(player, "Riga salvata.");
            }
            default -> {
            }
        }
        save();
        tick();
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return City.matching(List.of("crea", "preset", "riga", "togli", "sposta", "ruota", "muovi", "scala", "rimuovi",
                    "lista", "vicino", "ricarica"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("preset")) {
            ConfigurationSection section = presets.raw().getConfigurationSection("preset");
            return section == null ? List.of() : City.matching(new ArrayList<>(section.getKeys(false)), args[1]);
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("crea")) {
            return City.matching(new ArrayList<>(holos.keySet()), args[1]);
        }
        return List.of();
    }
}
