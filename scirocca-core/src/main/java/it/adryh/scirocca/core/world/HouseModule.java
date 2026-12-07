package it.adryh.scirocca.core.world;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.roles.Coins;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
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
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * Case in affitto: lo staff seleziona una zona con la bacchetta (/casa bacchetta) e la crea con /casa crea.
 * Chi affitta (lingotti forgiati, 7 giorni, rinnovabile) puo' aprire casse e porte, piazzare e rompere solo
 * le casse, e aggiungere membri. Alla scadenza la casa torna libera. Gli ologrammi "@casa:ID" mostrano
 * casa libera/occupata con tutte le info.
 */
public final class HouseModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId ZONE = ZoneId.of("Europe/Rome");
    private static final long DAY = 86_400_000L;

    private final City city;
    private final HologramModule holograms;
    private final Map<String, House> houses = new LinkedHashMap<>();

    /** Millisecondi che mancano alla scadenza dell'affitto piu' vicino del giocatore; -1 se non ha case (per la HUD). */
    public long rentLeftMillis(UUID id) {
        long best = -1;
        long now = System.currentTimeMillis();
        for (House h : houses.values()) {
            if (!h.free() && id.equals(h.owner)) {
                long left = Math.max(0, h.expires - now);
                best = best < 0 ? left : Math.min(best, left);
            }
        }
        return best;
    }
    private final Map<UUID, Location> first = new HashMap<>();
    private final Map<UUID, Location> second = new HashMap<>();
    private final NamespacedKey wandKey;
    private Coins coins;
    private int price;
    private int days;
    private int maxAheadDays;
    private int maxMembers;
    private int maxHouses;
    private final it.adryh.scirocca.core.vip.VipModule vips;
    private Set<Material> buildable;
    private BukkitTask task;

    private static final class House {
        final String id;
        final String world;
        int x1;
        int y1;
        int z1;
        int x2;
        int y2;
        int z2;
        UUID owner;
        String ownerName;
        final Map<UUID, String> members = new LinkedHashMap<>();
        long rentedAt;
        long expires;

        House(String id, String world) {
            this.id = id;
            this.world = world;
        }

        boolean contains(Location at) {
            return at.getWorld() != null && at.getWorld().getName().equals(world)
                    && at.getBlockX() >= x1 && at.getBlockX() <= x2
                    && at.getBlockY() >= y1 && at.getBlockY() <= y2
                    && at.getBlockZ() >= z1 && at.getBlockZ() <= z2;
        }

        boolean free() {
            return owner == null;
        }
    }

    public HouseModule(City city, HologramModule holograms, it.adryh.scirocca.core.vip.VipModule vips) {
        this.vips = vips;
        this.city = city;
        this.holograms = holograms;
        this.wandKey = new NamespacedKey(city.plugin(), "casa_bacchetta");
    }

    @Override
    public String id() {
        return "case";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("ologrammi");
    }

    @Override
    public void enable() {
        ConfigurationSection cfg = CitySettings.load(city.plugin(), "case.yml").raw();
        price = Math.max(0, cfg.getInt("lingotti-settimana", 5));
        days = Math.max(1, cfg.getInt("giorni", 7));
        maxAheadDays = Math.max(days, cfg.getInt("rinnovo-massimo-giorni", 14));
        maxMembers = Math.max(0, cfg.getInt("max-membri", 5));
        maxHouses = Math.max(1, cfg.getInt("max-case-per-giocatore", 1));
        buildable = cfg.getStringList("piazza-rompi").stream()
                .map(Material::matchMaterial).filter(m -> m != null).collect(Collectors.toSet());
        coins = new Coins(city.plugin());
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("casa", this);
        holograms.register("casa", this::hologramLines);
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::expire, 200L, 600L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        city.unbind("casa");
        houses.clear();
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "case-dati.yml");
    }

    private void load() {
        houses.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file()).getConfigurationSection("case");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            House house = new House(id, s.getString("mondo", "world"));
            house.x1 = s.getInt("x1");
            house.y1 = s.getInt("y1");
            house.z1 = s.getInt("z1");
            house.x2 = s.getInt("x2");
            house.y2 = s.getInt("y2");
            house.z2 = s.getInt("z2");
            String owner = s.getString("proprietario");
            if (owner != null) {
                try {
                    house.owner = UUID.fromString(owner);
                } catch (IllegalArgumentException ignored) {
                    house.owner = null;
                }
            }
            house.ownerName = s.getString("nome-proprietario", "?");
            for (String entry : s.getStringList("membri")) {
                int cut = entry.indexOf(':');
                if (cut > 0) {
                    try {
                        house.members.put(UUID.fromString(entry.substring(0, cut)), entry.substring(cut + 1));
                    } catch (IllegalArgumentException ignored) {
                        // riga rovinata: saltata
                    }
                }
            }
            house.rentedAt = s.getLong("affittata");
            house.expires = s.getLong("scade");
            houses.put(id, house);
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (House h : houses.values()) {
            String p = "case." + h.id + ".";
            yaml.set(p + "mondo", h.world);
            yaml.set(p + "x1", h.x1);
            yaml.set(p + "y1", h.y1);
            yaml.set(p + "z1", h.z1);
            yaml.set(p + "x2", h.x2);
            yaml.set(p + "y2", h.y2);
            yaml.set(p + "z2", h.z2);
            yaml.set(p + "proprietario", h.owner == null ? null : h.owner.toString());
            yaml.set(p + "nome-proprietario", h.ownerName);
            yaml.set(p + "membri", h.members.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).toList());
            yaml.set(p + "affittata", h.rentedAt);
            yaml.set(p + "scade", h.expires);
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare case-dati.yml: " + exception.getMessage());
        }
    }

    // ---- utilita' ----

    private void info(CommandSender sender, String text) {
        city.send(sender, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender sender, String text) {
        city.send(sender, "role-err", Placeholder.unparsed("msg", text));
    }

    private House houseAt(Location at) {
        for (House h : houses.values()) {
            if (h.contains(at)) {
                return h;
            }
        }
        return null;
    }

    private static boolean authorized(Player player, House house) {
        return !house.free() && (player.getUniqueId().equals(house.owner) || house.members.containsKey(player.getUniqueId()));
    }

    private static boolean bypass(Player player) {
        return player.hasPermission(City.ADMIN) && player.getGameMode() == GameMode.CREATIVE;
    }

    private long owned(UUID uuid) {
        return houses.values().stream().filter(h -> uuid.equals(h.owner)).count();
    }

    private static String left(long millis) {
        long minutes = Math.max(0, millis / 60_000L);
        long d = minutes / 1440;
        long h = (minutes % 1440) / 60;
        long m = minutes % 60;
        return d > 0 ? d + "g " + h + "h" : (h > 0 ? h + "h " + m + "m" : m + "m");
    }

    private static String date(long millis) {
        return DATE.format(Instant.ofEpochMilli(millis).atZone(ZONE));
    }

    /** Le righe MiniMessage di una casa: usate dall'ologramma "@casa:ID" e da /casa info. */
    private List<String> hologramLines(String id) {
        House h = houses.get(id);
        if (h == null) {
            return List.of("<red>Casa '" + id + "' inesistente");
        }
        List<String> lines = new ArrayList<>();
        if (h.free()) {
            lines.add("<green><bold>CASA LIBERA");
            lines.add("<gray>" + h.id);
            lines.add("<yellow>Affitto: " + price + " lingotti ogni " + days + " giorni");
            lines.add("<gray>Entra e scrivi <white>/casa affitta");
        } else {
            lines.add("<red><bold>CASA OCCUPATA");
            lines.add("<gray>" + h.id);
            lines.add("<gray>Proprietario: <white>" + h.ownerName);
            lines.add("<gray>Membri: <white>" + (h.members.isEmpty() ? "nessuno"
                    : String.join(", ", h.members.values())));
            lines.add("<gray>Affittata il: <white>" + date(h.rentedAt));
            lines.add("<gray>Scade il: <white>" + date(h.expires) + " <gray>(tra " + left(h.expires - System.currentTimeMillis()) + ")");
        }
        return lines;
    }

    private void expire() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (House h : houses.values()) {
            if (!h.free() && now >= h.expires) {
                Player owner = Bukkit.getPlayer(h.owner);
                if (owner != null) {
                    error(owner, "L'affitto della casa " + h.id + " e' scaduto: ora e' libera.");
                }
                clear(h);
                changed = true;
            }
        }
        if (changed) {
            save();
            holograms.refresh();
        }
    }

    private static void clear(House h) {
        h.owner = null;
        h.ownerName = null;
        h.members.clear();
        h.rentedAt = 0;
        h.expires = 0;
    }

    // ---- comandi ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            error(sender, "Solo in gioco.");
            return true;
        }
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = player.hasPermission(City.ADMIN);
        switch (sub) {
            case "bacchetta" -> {
                if (!admin) {
                    city.send(player, "no-permission");
                    return true;
                }
                wand(player);
            }
            case "crea" -> {
                if (admin) {
                    create(player, args);
                } else {
                    city.send(player, "no-permission");
                }
            }
            case "elimina" -> {
                if (admin) {
                    remove(player, args);
                } else {
                    city.send(player, "no-permission");
                }
            }
            case "libera" -> {
                if (admin) {
                    force(player, args);
                } else {
                    city.send(player, "no-permission");
                }
            }
            case "ologramma" -> {
                if (admin) {
                    hologram(player, args);
                } else {
                    city.send(player, "no-permission");
                }
            }
            case "lista" -> list(player);
            case "affitta" -> rent(player, args);
            case "rinnova" -> renew(player, args);
            case "aggiungi" -> addMember(player, args);
            case "rimuovi" -> removeMember(player, args);
            case "lascia" -> leave(player, args);
            default -> showInfo(player, args);
        }
        return true;
    }

    private void wand(Player player) {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        meta.displayName(Component.text("Bacchetta delle case"));
        meta.lore(List.of(Component.text("Click sinistro: primo angolo"), Component.text("Click destro: secondo angolo")));
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        wand.setItemMeta(meta);
        Coins.give(player, wand);
        info(player, "Click sinistro = primo angolo, click destro = secondo. Poi /casa crea <nome>.");
    }

    private void create(Player player, String[] args) {
        if (args.length < 2) {
            error(player, "Uso: /casa crea <nome>");
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        Location a = first.get(player.getUniqueId());
        Location b = second.get(player.getUniqueId());
        if (a == null || b == null || !a.getWorld().equals(b.getWorld())) {
            error(player, "Seleziona prima i due angoli con la bacchetta (/casa bacchetta).");
            return;
        }
        if (houses.containsKey(id)) {
            error(player, "Esiste gia' una casa con questo nome.");
            return;
        }
        House h = new House(id, a.getWorld().getName());
        h.x1 = Math.min(a.getBlockX(), b.getBlockX());
        h.y1 = Math.min(a.getBlockY(), b.getBlockY());
        h.z1 = Math.min(a.getBlockZ(), b.getBlockZ());
        h.x2 = Math.max(a.getBlockX(), b.getBlockX());
        h.y2 = Math.max(a.getBlockY(), b.getBlockY());
        h.z2 = Math.max(a.getBlockZ(), b.getBlockZ());
        houses.put(id, h);
        save();
        info(player, "Casa '" + id + "' creata. Metti l'ologramma con /casa ologramma " + id + ".");
    }

    private void remove(Player player, String[] args) {
        if (args.length < 2 || houses.remove(args[1].toLowerCase(Locale.ROOT)) == null) {
            error(player, "Uso: /casa elimina <nome> (casa esistente)");
            return;
        }
        save();
        holograms.refresh();
        info(player, "Casa eliminata.");
    }

    private void force(Player player, String[] args) {
        House h = args.length > 1 ? houses.get(args[1].toLowerCase(Locale.ROOT)) : houseAt(player.getLocation());
        if (h == null) {
            error(player, "Casa non trovata. Uso: /casa libera <nome>");
            return;
        }
        clear(h);
        save();
        holograms.refresh();
        info(player, "Casa " + h.id + " liberata.");
    }

    private void hologram(Player player, String[] args) {
        House h = args.length > 1 ? houses.get(args[1].toLowerCase(Locale.ROOT)) : houseAt(player.getLocation());
        if (h == null) {
            error(player, "Casa non trovata. Uso: /casa ologramma <nome>");
            return;
        }
        Bukkit.dispatchCommand(player, "ologramma crea casa-" + h.id + " @casa:" + h.id);
    }

    private void list(Player player) {
        if (houses.isEmpty()) {
            info(player, "Nessuna casa.");
            return;
        }
        houses.values().forEach(h -> info(player, h.id + ": " + (h.free() ? "libera" : "di " + h.ownerName
                + ", scade tra " + left(h.expires - System.currentTimeMillis()))));
    }

    private House target(Player player, String[] args, int index) {
        if (args.length > index) {
            return houses.get(args[index].toLowerCase(Locale.ROOT));
        }
        House here = houseAt(player.getLocation());
        if (here != null) {
            return here;
        }
        return houses.values().stream().filter(h -> player.getUniqueId().equals(h.owner)).findFirst().orElse(null);
    }

    private void showInfo(Player player, String[] args) {
        int index = args.length > 0 && args[0].equalsIgnoreCase("info") ? 1 : 0;
        House h = target(player, args, index);
        if (h == null) {
            error(player, "Nessuna casa qui. Uso: /casa info <nome> (lista: /casa lista)");
            return;
        }
        for (String line : hologramLines(h.id)) {
            player.sendMessage(SmallCapsText.of(MM.deserialize(line)));
        }
    }

    private boolean pay(Player player) {
        int have = coins.count(player.getInventory(), true);
        if (have < price) {
            error(player, "Servono " + price + " lingotti forgiati (ne hai " + have + ").");
            return false;
        }
        coins.remove(player.getInventory(), true, price);
        return true;
    }

    private void rent(Player player, String[] args) {
        House h = args.length > 1 ? houses.get(args[1].toLowerCase(Locale.ROOT)) : houseAt(player.getLocation());
        if (h == null) {
            error(player, "Mettiti dentro la casa oppure scrivi /casa affitta <nome>.");
            return;
        }
        if (!h.free()) {
            error(player, "Questa casa e' gia' occupata.");
            return;
        }
        int limit = maxHouses + vips.houses(player);
        if (owned(player.getUniqueId()) >= limit) {
            error(player, "Puoi affittare al massimo " + limit + " casa/e.");
            return;
        }
        if (!pay(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        h.owner = player.getUniqueId();
        h.ownerName = player.getName();
        h.members.clear();
        h.rentedAt = now;
        h.expires = now + days * DAY;
        save();
        holograms.refresh();
        info(player, "Hai affittato " + h.id + " per " + days + " giorni. Rinnova con /casa rinnova.");
    }

    private void renew(Player player, String[] args) {
        House h = target(player, args, 1);
        if (h == null || !player.getUniqueId().equals(h.owner)) {
            error(player, "Non hai una casa da rinnovare qui.");
            return;
        }
        long now = System.currentTimeMillis();
        if (h.expires - now + days * DAY > maxAheadDays * DAY) {
            error(player, "Puoi rinnovare al massimo fino a " + maxAheadDays + " giorni in anticipo.");
            return;
        }
        if (!pay(player)) {
            return;
        }
        h.expires += days * DAY;
        save();
        holograms.refresh();
        info(player, "Affitto rinnovato: scade il " + date(h.expires) + ".");
    }

    private void addMember(Player player, String[] args) {
        House h = target(player, args, 2);
        if (args.length < 2 || h == null || !player.getUniqueId().equals(h.owner)) {
            error(player, "Uso: /casa aggiungi <giocatore> (solo il proprietario)");
            return;
        }
        Player other = Bukkit.getPlayerExact(args[1]);
        if (other == null) {
            error(player, "Il giocatore deve essere online.");
            return;
        }
        if (other.getUniqueId().equals(h.owner) || h.members.containsKey(other.getUniqueId())) {
            error(player, "E' gia' dentro la casa.");
            return;
        }
        if (h.members.size() >= maxMembers) {
            error(player, "Massimo " + maxMembers + " membri.");
            return;
        }
        h.members.put(other.getUniqueId(), other.getName());
        save();
        holograms.refresh();
        info(player, other.getName() + " ora ha accesso alla casa.");
        info(other, player.getName() + " ti ha aggiunto alla casa " + h.id + ".");
    }

    private void removeMember(Player player, String[] args) {
        House h = target(player, args, 2);
        if (args.length < 2 || h == null || !player.getUniqueId().equals(h.owner)) {
            error(player, "Uso: /casa rimuovi <giocatore> (solo il proprietario)");
            return;
        }
        UUID found = h.members.entrySet().stream().filter(e -> e.getValue().equalsIgnoreCase(args[1]))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (found == null) {
            error(player, "Non e' un membro.");
            return;
        }
        h.members.remove(found);
        save();
        holograms.refresh();
        info(player, "Membro rimosso.");
    }

    private void leave(Player player, String[] args) {
        House h = target(player, args, 1);
        if (h == null || !player.getUniqueId().equals(h.owner)) {
            error(player, "Non hai una casa qui.");
            return;
        }
        clear(h);
        save();
        holograms.refresh();
        info(player, "Hai lasciato la casa (nessun rimborso).");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("info", "lista", "affitta", "rinnova", "aggiungi", "rimuovi", "lascia"));
            if (sender.hasPermission(City.ADMIN)) {
                subs.addAll(List.of("bacchetta", "crea", "elimina", "libera", "ologramma"));
            }
            return City.matching(subs, args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (List.of("aggiungi", "rimuovi").contains(sub)) {
                return City.playerNames(sender, args[1]);
            }
            if (List.of("info", "affitta", "rinnova", "lascia", "elimina", "libera", "ologramma").contains(sub)) {
                return City.matching(new ArrayList<>(houses.keySet()), args[1]);
            }
        }
        return List.of();
    }

    // ---- protezione ----

    private boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    private void deny(Player player) {
        player.sendActionBar(SmallCapsText.of(Component.text("Questa casa non e' tua.")));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }
        Player player = event.getPlayer();
        Action action = event.getAction();
        if (isWand(event.getItem()) && player.hasPermission(City.ADMIN)) {
            event.setCancelled(true);
            Location at = event.getClickedBlock().getLocation();
            if (action == Action.LEFT_CLICK_BLOCK) {
                first.put(player.getUniqueId(), at);
                info(player, "Primo angolo: " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ());
            } else if (action == Action.RIGHT_CLICK_BLOCK) {
                second.put(player.getUniqueId(), at);
                info(player, "Secondo angolo: " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ());
            }
            return;
        }
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        House h = houseAt(event.getClickedBlock().getLocation());
        if (h == null || bypass(player) || authorized(player, h)) {
            return;
        }
        event.setCancelled(true);
        deny(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        House h = houseAt(event.getBlock().getLocation());
        Player player = event.getPlayer();
        if (h == null || bypass(player)) {
            return;
        }
        if (authorized(player, h) && buildable.contains(event.getBlock().getType())) {
            return;
        }
        event.setCancelled(true);
        deny(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        House h = houseAt(event.getBlockPlaced().getLocation());
        Player player = event.getPlayer();
        if (h == null || bypass(player)) {
            return;
        }
        if (authorized(player, h) && buildable.contains(event.getBlockPlaced().getType())) {
            return;
        }
        event.setCancelled(true);
        deny(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (houseAt(event.getBlock().getLocation()) != null && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (houseAt(event.getBlock().getLocation()) != null && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> houseAt(block.getLocation()) != null);
    }
}
