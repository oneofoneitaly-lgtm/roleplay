package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Il mondo si rimette a posto da solo: le porte (che si sfondano solo con un'ascia di ferro) tornano
 * dopo 9 minuti, i tronchi ricrescono dopo 2, i filoni di carbone, ferro, oro e diamante tornano,
 * le piante mature raccolte vengono riseminate. Le attese sopravvivono al riavvio del server.
 */
public final class RegrowModule implements SciroccaModule, Listener {

    private static final Set<Material> ORES = Set.of(Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
            Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE);
    private static final Set<Material> CROPS = Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES,
            Material.BEETROOTS, Material.NETHER_WART);

    /** Un blocco da rimettere: {@code placeholder} è ciò che ci sta nel frattempo ("" = aria). */
    private record Entry(UUID world, int x, int y, int z, long due, String placeholder, String data) {
        String encode() {
            return world + "|" + x + "|" + y + "|" + z + "|" + due + "|" + placeholder + "|" + data;
        }

        static Entry decode(String line) {
            String[] parts = line.split("\\|", 7);
            return new Entry(UUID.fromString(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]), Long.parseLong(parts[4]), parts[5], parts[6]);
        }
    }

    private final City city;
    private final List<Entry> entries = new ArrayList<>();
    private final Set<String> placed = new HashSet<>();
    private long doorMillis;
    private long logMillis;
    private long oreMillis;
    private long cropMillis;
    private boolean dirty;
    private int ticks;
    private BukkitTask task;

    public RegrowModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "rigenerazione";
    }

    @Override
    public void enable() {
        var config = CitySettings.load(city.plugin(), "rigenerazione.yml").raw();
        doorMillis = config.getLong("porte-minuti", 9) * 60_000L;
        logMillis = config.getLong("tronchi-minuti", 2) * 60_000L;
        oreMillis = config.getLong("minerali-minuti", 5) * 60_000L;
        cropMillis = config.getLong("raccolti-secondi", 2) * 1000L;
        File file = dataFile();
        if (file.exists()) {
            for (String line : YamlConfiguration.loadConfiguration(file).getStringList("voci")) {
                try {
                    entries.add(Entry.decode(line));
                } catch (RuntimeException broken) {
                    city.plugin().getLogger().warning("Voce di rigenerazione illeggibile: " + line);
                }
            }
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 40, 40);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        save();
        entries.clear();
        placed.clear();
    }

    private File dataFile() {
        return new File(city.plugin().getDataFolder(), "rigenerazione-dati.yml");
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("voci", entries.stream().map(Entry::encode).toList());
        try {
            yaml.save(dataFile());
            dirty = false;
        } catch (IOException e) {
            city.plugin().getLogger().log(Level.WARNING, "Impossibile salvare la rigenerazione", e);
        }
    }

    // ---- rottura ----

    private static boolean isAdmin(Player player) {
        return player.hasPermission(City.ADMIN) && player.getGameMode() == GameMode.CREATIVE;
    }

    private static String where(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    /** Le porte non si rompono a mani nude: serve un'ascia di ferro. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDoor(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!Tag.DOORS.isTagged(event.getBlock().getType()) || isAdmin(player)) {
            return;
        }
        if (player.getInventory().getItemInMainHand().getType() != Material.IRON_AXE) {
            event.setCancelled(true);
            player.sendActionBar(city.messages().get("door-need-axe"));
            return;
        }
        event.setDropItems(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Material type = event.getBlockPlaced().getType();
        if (Tag.LOGS.isTagged(type) || ORES.contains(type)) {
            if (placed.size() > 100_000) {
                placed.clear();
            }
            placed.add(where(event.getBlockPlaced()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isAdmin(event.getPlayer())) {
            return;
        }
        Block block = event.getBlock();
        Material type = block.getType();
        long now = System.currentTimeMillis();
        BlockData data = block.getBlockData();
        if (Tag.DOORS.isTagged(type) && data instanceof Bisected door) {
            Block other = block.getRelative(0, door.getHalf() == Bisected.Half.BOTTOM ? 1 : -1, 0);
            Block lower = door.getHalf() == Bisected.Half.BOTTOM ? block : other;
            Block upper = door.getHalf() == Bisected.Half.BOTTOM ? other : block;
            add(lower, now + doorMillis, "", lower.getBlockData());
            add(upper, now + doorMillis, "", upper.getBlockData());
        } else if (Tag.LOGS.isTagged(type)) {
            if (!placed.remove(where(block))) {
                add(block, now + logMillis, "", data);
            }
        } else if (ORES.contains(type)) {
            if (!placed.remove(where(block))) {
                String filler = type.name().startsWith("DEEPSLATE_") ? "DEEPSLATE" : "STONE";
                add(block, now + oreMillis, filler, data);
                Material fill = Material.valueOf(filler);
                Bukkit.getScheduler().runTask(city.plugin(), () -> block.setType(fill, false));
            }
        } else if (CROPS.contains(type) && data instanceof Ageable crop && crop.getAge() == crop.getMaximumAge()) {
            Ageable young = (Ageable) data.clone();
            young.setAge(0);
            add(block, now + cropMillis, "", young);
        }
    }

    private void add(Block block, long due, String placeholder, BlockData data) {
        entries.add(new Entry(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), due,
                placeholder, data.getAsString()));
        dirty = true;
    }

    // ---- ripristino ----

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (entry.due() > now) {
                continue;
            }
            World world = Bukkit.getWorld(entry.world());
            if (world == null) {
                continue;
            }
            if (!world.isChunkLoaded(entry.x() >> 4, entry.z() >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(entry.x(), entry.y(), entry.z());
            boolean free = block.getType().isAir() || block.isLiquid()
                    || (!entry.placeholder().isEmpty() && block.getType().name().equals(entry.placeholder()));
            if (free) {
                try {
                    block.setBlockData(Bukkit.createBlockData(entry.data()), false);
                } catch (IllegalArgumentException broken) {
                    city.plugin().getLogger().warning("Blocco da rigenerare non valido: " + entry.data());
                }
            }
            iterator.remove();
            dirty = true;
        }
        ticks++;
        if (dirty && ticks % 15 == 0) {
            save();
        }
    }
}
