package it.adryh.scirocca.core.world;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.roles.Coins;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

/**
 * Regioni con un nome (borghi, quartieri, foreste): lo staff le disegna con la bacchetta e la HUD mostra
 * a ciascuno il nome della regione in cui si trova. Se due regioni si sovrappongono vince la più piccola.
 * Non protegge niente: serve solo a dare un nome ai luoghi.
 */
public final class RegionModule implements SciroccaModule, Listener, TabExecutor {

    private final City city;
    private final Map<String, Region> regions = new LinkedHashMap<>();
    private final Map<UUID, Location> first = new HashMap<>();
    private final Map<UUID, Location> second = new HashMap<>();
    private final NamespacedKey wandKey;
    private String fallback = "Terre libere";

    private static final class Region {
        final String id;
        String name;
        final String world;
        int x1;
        int y1;
        int z1;
        int x2;
        int y2;
        int z2;

        Region(String id, String name, String world) {
            this.id = id;
            this.name = name;
            this.world = world;
        }

        boolean contains(Location at) {
            return at.getWorld() != null && at.getWorld().getName().equals(world)
                    && at.getBlockX() >= x1 && at.getBlockX() <= x2
                    && at.getBlockY() >= y1 && at.getBlockY() <= y2
                    && at.getBlockZ() >= z1 && at.getBlockZ() <= z2;
        }

        long volume() {
            return (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1);
        }
    }

    public RegionModule(City city) {
        this.city = city;
        this.wandKey = new NamespacedKey(city.plugin(), "regione_bacchetta");
    }

    @Override
    public String id() {
        return "regioni";
    }

    @Override
    public void enable() {
        fallback = city.settings().text("hud.regione-predefinita");
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("regione", this);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind("regione");
        regions.clear();
        first.clear();
        second.clear();
    }

    /** Il nome della regione in cui si trova il punto, oppure quello predefinito. */
    public String nameAt(Location at) {
        Region best = regionAt(at);
        return best == null ? fallback : best.name;
    }

    private Region regionAt(Location at) {
        Region best = null;
        for (Region region : regions.values()) {
            if (region.contains(at) && (best == null || region.volume() < best.volume())) {
                best = region;
            }
        }
        return best;
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "regioni-dati.yml");
    }

    private void load() {
        regions.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file()).getConfigurationSection("regioni");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            Region region = new Region(id, s.getString("nome", id), s.getString("mondo", "world"));
            region.x1 = s.getInt("x1");
            region.y1 = s.getInt("y1");
            region.z1 = s.getInt("z1");
            region.x2 = s.getInt("x2");
            region.y2 = s.getInt("y2");
            region.z2 = s.getInt("z2");
            regions.put(id, region);
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Region r : regions.values()) {
            String p = "regioni." + r.id + ".";
            yaml.set(p + "nome", r.name);
            yaml.set(p + "mondo", r.world);
            yaml.set(p + "x1", r.x1);
            yaml.set(p + "y1", r.y1);
            yaml.set(p + "z1", r.z1);
            yaml.set(p + "x2", r.x2);
            yaml.set(p + "y2", r.y2);
            yaml.set(p + "z2", r.z2);
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare regioni-dati.yml: " + exception.getMessage());
        }
    }

    // ---- comandi ----

    private void info(CommandSender sender, String text) {
        city.send(sender, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender sender, String text) {
        city.send(sender, "role-err", Placeholder.unparsed("msg", text));
    }

    private static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String join(String[] args, int from) {
        return String.join(" ", java.util.Arrays.copyOfRange(args, from, args.length)).trim();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            city.send(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player player)) {
            error(sender, "Solo in gioco.");
            return true;
        }
        String sub = args.length == 0 ? "aiuto" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "bacchetta" -> wand(player);
            case "crea" -> create(player, args);
            case "ridisegna" -> redraw(player, args);
            case "rinomina" -> rename(player, args);
            case "elimina" -> remove(player, args);
            case "lista" -> list(player);
            case "info" -> here(player);
            default -> {
                info(player, "/regione bacchetta  - ricevi la bacchetta");
                info(player, "/regione crea <nome>  - crea la regione tra i due angoli");
                info(player, "/regione ridisegna <nome>  - nuovi angoli per una regione");
                info(player, "/regione rinomina <nome> = <nuovo nome>");
                info(player, "/regione elimina <nome>  |  /regione lista  |  /regione info");
            }
        }
        return true;
    }

    private void wand(Player player) {
        ItemStack wand = new ItemStack(Material.STICK);
        ItemMeta meta = wand.getItemMeta();
        meta.displayName(Component.text("Bacchetta delle regioni"));
        meta.lore(List.of(Component.text("Click sinistro: primo angolo"), Component.text("Click destro: secondo angolo")));
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        wand.setItemMeta(meta);
        Coins.give(player, wand);
        info(player, "Click sinistro = primo angolo, click destro = secondo. Poi /regione crea <nome>.");
    }

    private boolean selected(Player player) {
        Location a = first.get(player.getUniqueId());
        Location b = second.get(player.getUniqueId());
        if (a == null || b == null || !a.getWorld().equals(b.getWorld())) {
            error(player, "Seleziona prima i due angoli con la bacchetta (/regione bacchetta).");
            return false;
        }
        return true;
    }

    private void fillBox(Region region, Player player) {
        Location a = first.get(player.getUniqueId());
        Location b = second.get(player.getUniqueId());
        region.x1 = Math.min(a.getBlockX(), b.getBlockX());
        region.y1 = Math.min(a.getBlockY(), b.getBlockY());
        region.z1 = Math.min(a.getBlockZ(), b.getBlockZ());
        region.x2 = Math.max(a.getBlockX(), b.getBlockX());
        region.y2 = Math.max(a.getBlockY(), b.getBlockY());
        region.z2 = Math.max(a.getBlockZ(), b.getBlockZ());
    }

    private void create(Player player, String[] args) {
        String name = join(args, 1);
        String id = slug(name);
        if (id.isEmpty()) {
            error(player, "Uso: /regione crea <nome>");
            return;
        }
        if (regions.containsKey(id)) {
            error(player, "Esiste gia' una regione con questo nome.");
            return;
        }
        if (!selected(player)) {
            return;
        }
        Region region = new Region(id, name, first.get(player.getUniqueId()).getWorld().getName());
        fillBox(region, player);
        regions.put(id, region);
        save();
        info(player, "Regione '" + name + "' creata (" + region.volume() + " blocchi).");
    }

    private void redraw(Player player, String[] args) {
        Region region = regions.get(slug(join(args, 1)));
        if (region == null) {
            error(player, "Uso: /regione ridisegna <nome> (regione esistente)");
            return;
        }
        if (!selected(player)) {
            return;
        }
        if (!first.get(player.getUniqueId()).getWorld().getName().equals(region.world)) {
            error(player, "I due angoli devono stare nel mondo della regione (" + region.world + ").");
            return;
        }
        fillBox(region, player);
        save();
        info(player, "Regione '" + region.name + "' ridisegnata.");
    }

    private void rename(Player player, String[] args) {
        String all = join(args, 1);
        int cut = all.indexOf('=');
        Region region = cut < 0 ? null : regions.get(slug(all.substring(0, cut)));
        String name = cut < 0 ? "" : all.substring(cut + 1).trim();
        if (region == null || name.isEmpty()) {
            error(player, "Uso: /regione rinomina <nome> = <nuovo nome>");
            return;
        }
        region.name = name;
        save();
        info(player, "Regione rinominata: " + name);
    }

    private void remove(Player player, String[] args) {
        if (regions.remove(slug(join(args, 1))) == null) {
            error(player, "Uso: /regione elimina <nome> (regione esistente)");
            return;
        }
        save();
        info(player, "Regione eliminata.");
    }

    private void list(Player player) {
        if (regions.isEmpty()) {
            info(player, "Nessuna regione.");
            return;
        }
        regions.values().forEach(r -> info(player, r.name + " - " + r.world + " (" + r.x1 + " " + r.y1 + " " + r.z1
                + " / " + r.x2 + " " + r.y2 + " " + r.z2 + ")"));
    }

    private void here(Player player) {
        Region region = regionAt(player.getLocation());
        info(player, region == null ? "Qui non c'e' nessuna regione (si vede \"" + fallback + "\")."
                : "Sei in: " + region.name);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return City.matching(List.of("bacchetta", "crea", "ridisegna", "rinomina", "elimina", "lista", "info"),
                    args[0]);
        }
        if (args.length == 2 && List.of("ridisegna", "rinomina", "elimina").contains(args[0].toLowerCase(Locale.ROOT))) {
            return City.matching(new ArrayList<>(regions.keySet()), args[1]);
        }
        return List.of();
    }

    // ---- bacchetta ----

    private boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!isWand(event.getItem()) || !player.hasPermission(City.ADMIN)) {
            return;
        }
        event.setCancelled(true);
        Location at = event.getClickedBlock().getLocation();
        String point = at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            first.put(player.getUniqueId(), at);
            info(player, "Primo angolo: " + point);
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            second.put(player.getUniqueId(), at);
            info(player, "Secondo angolo: " + point);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        first.remove(event.getPlayer().getUniqueId());
        second.remove(event.getPlayer().getUniqueId());
    }
}
