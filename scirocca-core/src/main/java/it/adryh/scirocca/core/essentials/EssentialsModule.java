package it.adryh.scirocca.core.essentials;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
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
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.jetbrains.annotations.NotNull;

/**
 * I comandi di tutti i giorni, come EssentialsX ma fatti in casa: spawn (posizione E direzione dove guarda lo staff),
 * home, warp, richieste di teletrasporto, back e qualche comando da staff (gamemode, volo, cura, invsee...).
 * I dati stanno in {@code essenziali-dati.yml}.
 */
public final class EssentialsModule implements SciroccaModule, Listener, TabExecutor {

    private static final List<String> COMMANDS = List.of("spawn", "setspawn", "sethome", "home", "delhome", "homes",
            "setwarp", "warp", "delwarp", "warps", "tpa", "tpaccept", "tpdeny", "back", "gm", "fly", "heal", "feed",
            "tpto", "tphere", "invsee", "annuncio", "velocita");

    private final City city;
    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();
    private final Map<String, Location> warps = new LinkedHashMap<>();
    private final Map<UUID, Location> backs = new HashMap<>();
    private final Map<UUID, Request> requests = new HashMap<>();
    private Location spawn;
    private final Map<UUID, org.bukkit.scheduler.BukkitTask> waiting = new HashMap<>();

    private record Request(UUID from, long expires) {
    }

    private final it.adryh.scirocca.core.vip.VipModule vips;

    public EssentialsModule(City city, it.adryh.scirocca.core.vip.VipModule vips) {
        this.city = city;
        this.vips = vips;
    }

    @Override
    public String id() {
        return "essenziali";
    }

    @Override
    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        COMMANDS.forEach(name -> city.bind(name, this));
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        new java.util.ArrayList<>(waiting.keySet()).forEach(this::cancelWait);
        city.unbind(COMMANDS.toArray(String[]::new));
        homes.clear();
        warps.clear();
        backs.clear();
        requests.clear();
        spawn = null;
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "essenziali-dati.yml");
    }

    private void load() {
        homes.clear();
        warps.clear();
        spawn = null;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file());
        try {
            spawn = yaml.getLocation("spawn");
            ConfigurationSection w = yaml.getConfigurationSection("warp");
            if (w != null) {
                for (String name : w.getKeys(false)) {
                    Location at = w.getLocation(name);
                    if (at != null) {
                        warps.put(name, at);
                    }
                }
            }
            ConfigurationSection h = yaml.getConfigurationSection("home");
            if (h != null) {
                for (String uuid : h.getKeys(false)) {
                    ConfigurationSection own = h.getConfigurationSection(uuid);
                    if (own == null) {
                        continue;
                    }
                    Map<String, Location> list = new LinkedHashMap<>();
                    for (String name : own.getKeys(false)) {
                        Location at = own.getLocation(name);
                        if (at != null) {
                            list.put(name, at);
                        }
                    }
                    homes.put(UUID.fromString(uuid), list);
                }
            }
        } catch (RuntimeException exception) {
            city.plugin().getLogger().warning("essenziali-dati.yml non letto del tutto: " + exception.getMessage());
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawn", spawn);
        warps.forEach((name, at) -> yaml.set("warp." + name, at));
        homes.forEach((uuid, list) -> list.forEach((name, at) -> yaml.set("home." + uuid + "." + name, at)));
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare essenziali-dati.yml: " + exception.getMessage());
        }
    }

    // ---- utilita' ----

    private void info(CommandSender sender, String text) {
        city.send(sender, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender sender, String text) {
        city.send(sender, "role-err", Placeholder.unparsed("msg", text));
    }

    private static String key(String[] args, int index) {
        return args.length > index ? args[index].toLowerCase(Locale.ROOT) : "";
    }

    private boolean staff(CommandSender sender) {
        if (sender.hasPermission(City.ADMIN)) {
            return true;
        }
        city.send(sender, "no-permission");
        return false;
    }

    private Player target(CommandSender sender, String[] args, int index) {
        if (args.length > index) {
            Player found = Bukkit.getPlayerExact(args[index]);
            if (found == null) {
                city.send(sender, "player-offline");
            }
            return found;
        }
        if (sender instanceof Player self) {
            return self;
        }
        error(sender, "Indica un giocatore.");
        return null;
    }

    /** Teletrasporto con attesa da fermi (5 secondi di serie): staff e VIP partono subito. */
    private void goWarm(Player player, Location where) {
        int seconds = city.settings().number("essenziali.attesa-secondi");
        if (seconds <= 0 || player.hasPermission(City.ADMIN) || vips.tierOf(player).isPresent()) {
            go(player, where);
            return;
        }
        cancelWait(player.getUniqueId());
        Location start = player.getLocation();
        info(player, "Non ti muovere per " + seconds + " secondi... (i VIP partono subito)");
        int[] left = {seconds};
        waiting.put(player.getUniqueId(), Bukkit.getScheduler().runTaskTimer(city.plugin(), () -> {
            if (!player.isOnline() || !start.getWorld().equals(player.getWorld())
                    || start.distanceSquared(player.getLocation()) > 0.5) {
                cancelWait(player.getUniqueId());
                if (player.isOnline()) {
                    error(player, "Ti sei mosso: teletrasporto annullato.");
                }
                return;
            }
            if (--left[0] <= 0) {
                cancelWait(player.getUniqueId());
                go(player, where);
            }
        }, 20L, 20L));
    }

    private void cancelWait(UUID uuid) {
        org.bukkit.scheduler.BukkitTask task = waiting.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    private void go(Player player, Location where) {
        backs.put(player.getUniqueId(), player.getLocation());
        player.teleport(where);
    }

    // ---- comandi ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("annuncio")) {
            if (staff(sender)) {
                announce(sender, args);
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            error(sender, "Solo in gioco.");
            return true;
        }
        switch (name) {
            case "spawn" -> {
                if (spawn == null) {
                    error(player, "Lo spawn non e' ancora stato impostato.");
                } else {
                    goWarm(player, spawn);
                }
            }
            case "setspawn" -> {
                if (staff(player)) {
                    setSpawn(player);
                }
            }
            case "sethome" -> setHome(player, args);
            case "home" -> home(player, args);
            case "delhome" -> delHome(player, args);
            case "homes" -> listHomes(player);
            case "setwarp" -> {
                if (staff(player)) {
                    setWarp(player, args);
                }
            }
            case "delwarp" -> {
                if (staff(player)) {
                    delWarp(player, args);
                }
            }
            case "warp" -> warp(player, args);
            case "warps" -> info(player, warps.isEmpty() ? "Nessun warp." : "Warp: " + String.join(", ", warps.keySet()));
            case "tpa" -> tpa(player, args);
            case "tpaccept" -> answer(player, true);
            case "tpdeny" -> answer(player, false);
            case "back" -> back(player);
            case "gm" -> {
                if (staff(player)) {
                    gamemode(player, args);
                }
            }
            case "fly" -> {
                if (staff(player)) {
                    fly(player, args);
                }
            }
            case "heal" -> {
                if (staff(player)) {
                    heal(player, args, true);
                }
            }
            case "feed" -> {
                if (staff(player)) {
                    heal(player, args, false);
                }
            }
            case "tpto" -> {
                if (staff(player)) {
                    Player other = target(player, args, 0);
                    if (other != null) {
                        go(player, other.getLocation());
                    }
                }
            }
            case "tphere" -> {
                if (staff(player)) {
                    Player other = target(player, args, 0);
                    if (other != null) {
                        go(other, player.getLocation());
                    }
                }
            }
            case "invsee" -> {
                if (staff(player)) {
                    Player other = target(player, args, 0);
                    if (other != null) {
                        player.openInventory(other.getInventory());
                    }
                }
            }
            case "velocita" -> {
                if (staff(player)) {
                    speed(player, args);
                }
            }
            default -> { }
        }
        return true;
    }

    /** Lo spawn e' dove sei e verso dove guardi: posizione, rotazione e inclinazione. */
    private void setSpawn(Player player) {
        Location at = player.getLocation();
        spawn = at.clone();
        World world = at.getWorld();
        world.setSpawnLocation(at.getBlockX(), at.getBlockY(), at.getBlockZ(), at.getYaw());
        save();
        info(player, "Spawn impostato qui, nella direzione in cui guardi (" + Math.round(at.getYaw()) + " gradi).");
    }

    private void setHome(Player player, String[] args) {
        String name = args.length > 0 ? key(args, 0) : "casa";
        Map<String, Location> own = homes.computeIfAbsent(player.getUniqueId(), uuid -> new LinkedHashMap<>());
        int max = Math.max(1, city.settings().number("essenziali.max-home")) + vips.homes(player);
        if (!own.containsKey(name) && own.size() >= max && !player.hasPermission(City.ADMIN)) {
            error(player, "Puoi avere al massimo " + max + " home. Cancellane una con /delhome.");
            return;
        }
        own.put(name, player.getLocation().clone());
        save();
        info(player, "Home '" + name + "' salvata.");
    }

    private void home(Player player, String[] args) {
        Map<String, Location> own = homes.getOrDefault(player.getUniqueId(), Map.of());
        String name = args.length > 0 ? key(args, 0) : (own.containsKey("casa") ? "casa"
                : own.keySet().stream().findFirst().orElse("casa"));
        Location at = own.get(name);
        if (at == null) {
            error(player, own.isEmpty() ? "Non hai nessuna home: usa /sethome." : "Home non trovata. Le tue: "
                    + String.join(", ", own.keySet()));
            return;
        }
        goWarm(player, at);
    }

    private void delHome(Player player, String[] args) {
        Map<String, Location> own = homes.getOrDefault(player.getUniqueId(), Map.of());
        if (own.remove(key(args, 0)) == null) {
            error(player, "Uso: /delhome <nome>. Le tue: " + String.join(", ", own.keySet()));
            return;
        }
        save();
        info(player, "Home eliminata.");
    }

    private void listHomes(Player player) {
        Map<String, Location> own = homes.getOrDefault(player.getUniqueId(), Map.of());
        info(player, own.isEmpty() ? "Nessuna home." : "Le tue home: " + String.join(", ", own.keySet()));
    }

    private void setWarp(Player player, String[] args) {
        String name = key(args, 0);
        if (name.isEmpty()) {
            error(player, "Uso: /setwarp <nome>");
            return;
        }
        warps.put(name, player.getLocation().clone());
        save();
        info(player, "Warp '" + name + "' creato qui.");
    }

    private void delWarp(Player player, String[] args) {
        if (warps.remove(key(args, 0)) == null) {
            error(player, "Uso: /delwarp <nome>");
            return;
        }
        save();
        info(player, "Warp eliminato.");
    }

    private void warp(Player player, String[] args) {
        Location at = warps.get(key(args, 0));
        if (at == null) {
            error(player, warps.isEmpty() ? "Nessun warp." : "Uso: /warp <nome>. Warp: " + String.join(", ", warps.keySet()));
            return;
        }
        goWarm(player, at);
    }

    private void tpa(Player player, String[] args) {
        Player other = target(player, args, 0);
        if (other == null) {
            return;
        }
        if (other.equals(player)) {
            error(player, "Non puoi teletrasportarti da solo da te stesso.");
            return;
        }
        long seconds = Math.max(10, city.settings().number("essenziali.tpa-secondi"));
        requests.put(other.getUniqueId(), new Request(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000));
        info(player, "Richiesta inviata a " + other.getName() + ".");
        info(other, player.getName() + " vuole teletrasportarsi da te: /tpaccept o /tpdeny (entro " + seconds + " secondi).");
    }

    private void answer(Player player, boolean accept) {
        Request request = requests.remove(player.getUniqueId());
        if (request == null || request.expires() < System.currentTimeMillis()) {
            error(player, "Nessuna richiesta di teletrasporto.");
            return;
        }
        Player from = Bukkit.getPlayer(request.from());
        if (from == null) {
            error(player, "Il giocatore e' uscito.");
            return;
        }
        if (accept) {
            info(player, "Richiesta accettata.");
            go(from, player.getLocation());
        } else {
            info(player, "Richiesta rifiutata.");
            info(from, player.getName() + " ha rifiutato.");
        }
    }

    private void back(Player player) {
        Location at = backs.get(player.getUniqueId());
        if (at == null) {
            error(player, "Non c'e' un posto dove tornare.");
            return;
        }
        goWarm(player, at);
    }

    private void gamemode(Player player, String[] args) {
        if (args.length == 0) {
            error(player, "Uso: /gm <0|1|2|3> [giocatore]");
            return;
        }
        GameMode mode = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival", "sopravvivenza" -> GameMode.SURVIVAL;
            case "1", "c", "creative", "creativa" -> GameMode.CREATIVE;
            case "2", "a", "adventure", "avventura" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator", "spettatore" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (mode == null) {
            error(player, "Modalita' non valida: 0, 1, 2 o 3.");
            return;
        }
        Player other = target(player, args, 1);
        if (other != null) {
            other.setGameMode(mode);
            info(player, other.getName() + " ora e' in " + mode.name().toLowerCase(Locale.ROOT) + ".");
        }
    }

    private void fly(Player player, String[] args) {
        Player other = target(player, args, 0);
        if (other == null) {
            return;
        }
        boolean on = !other.getAllowFlight();
        other.setAllowFlight(on);
        if (!on) {
            other.setFlying(false);
        }
        info(player, "Volo " + (on ? "attivo" : "disattivato") + " per " + other.getName() + ".");
    }

    private void heal(Player player, String[] args, boolean life) {
        Player other = target(player, args, 0);
        if (other == null) {
            return;
        }
        if (life) {
            AttributeInstance max = other.getAttribute(Attribute.MAX_HEALTH);
            other.setHealth(max == null ? 20 : max.getValue());
            other.setFireTicks(0);
        }
        other.setFoodLevel(20);
        other.setSaturation(20f);
        info(player, other.getName() + (life ? " curato." : " sfamato."));
    }

    private void speed(Player player, String[] args) {
        int level;
        try {
            level = Integer.parseInt(args.length > 0 ? args[0] : "");
        } catch (NumberFormatException e) {
            error(player, "Uso: /velocita <1-10>");
            return;
        }
        level = Math.max(1, Math.min(10, level));
        float value = level / 10f;
        if (player.isFlying()) {
            player.setFlySpeed(value);
        } else {
            player.setWalkSpeed(value);
        }
        info(player, "Velocita impostata a " + level + ".");
    }

    private void announce(CommandSender sender, String[] args) {
        if (args.length == 0) {
            error(sender, "Uso: /annuncio <messaggio>");
            return;
        }
        Bukkit.broadcast(Component.text("[Annuncio] " + String.join(" ", args)));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            if (List.of("home", "delhome").contains(name) && sender instanceof Player player) {
                return City.matching(new ArrayList<>(homes.getOrDefault(player.getUniqueId(), Map.of()).keySet()),
                        args[0]);
            }
            if (List.of("warp", "delwarp").contains(name)) {
                return City.matching(new ArrayList<>(warps.keySet()), args[0]);
            }
            if (List.of("tpa", "tpto", "tphere", "invsee", "fly", "heal", "feed").contains(name)) {
                return City.playerNames(sender, args[0]);
            }
            if (name.equals("gm")) {
                return City.matching(List.of("0", "1", "2", "3"), args[0]);
            }
        }
        if (args.length == 2 && name.equals("gm")) {
            return City.playerNames(sender, args[1]);
        }
        return List.of();
    }

    // ---- eventi ----

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPlayedBefore() && spawn != null) {
            // Il primo ingresso: allo spawn, guardando dove ha deciso lo staff.
            Bukkit.getScheduler().runTask(city.plugin(), () -> {
                if (player.isOnline()) {
                    player.teleport(spawn);
                }
            });
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (spawn != null && !event.isBedSpawn() && !event.isAnchorSpawn()) {
            event.setRespawnLocation(spawn);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        backs.put(event.getPlayer().getUniqueId(), event.getPlayer().getLocation());
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND) {
            backs.put(event.getPlayer().getUniqueId(), event.getFrom());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelWait(event.getPlayer().getUniqueId());
        backs.remove(event.getPlayer().getUniqueId());
        requests.remove(event.getPlayer().getUniqueId());
    }
}
