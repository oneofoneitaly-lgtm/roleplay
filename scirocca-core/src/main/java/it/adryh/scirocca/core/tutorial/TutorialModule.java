package it.adryh.scirocca.core.tutorial;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.city.Places;
import it.adryh.scirocca.core.hud.HudModule;
import it.adryh.scirocca.core.jobs.JobService;
import it.adryh.scirocca.core.roles.Coins;
import it.adryh.scirocca.core.world.NpcModule;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * Il tutorial obbligatorio per tutti i giocatori: scegli un lavoro (pescatore o coltivatore), lavora finche' hai le
 * monete per un lingotto, fatti forgiare le monete dal fabbro, deposita in banca. A destra nella HUD c'e' il pannello
 * dei passi, in alto sotto la riga principale una freccia indica dove andare. Le mete sono gli NPC gia' piazzati
 * (Mestierante, Fabbro, Banchiere, Contadino) e, per la pesca e il campo, i punti scelti dallo staff con
 * {@code /tutorial punto pesca|campo}.
 */
public final class TutorialModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String SPOT_FISH = "tutorial-pesca";
    private static final String SPOT_FIELD = "tutorial-campo";
    private static final Set<String> TUTORIAL_JOBS = Set.of("pescatore", "coltivatore");

    /** I passi, nell'ordine. */
    private enum Step { LAVORO, GUADAGNA, FORGIA, DEPOSITA }

    private final City city;
    private final JobService jobs;
    private final HudModule hud;
    private final NpcModule npcs;
    private final Places places;
    private final Coins coins;
    private final Map<UUID, Step> steps = new HashMap<>();
    private final Set<UUID> done = new HashSet<>();
    private final Set<UUID> hadIngots = new HashSet<>();
    private int needCoins = 10;
    private int rounds;
    private BukkitTask task;

    public TutorialModule(City city, JobService jobs, HudModule hud, NpcModule npcs, Places places) {
        this.city = city;
        this.jobs = jobs;
        this.hud = hud;
        this.npcs = npcs;
        this.places = places;
        this.coins = new Coins(city.plugin());
    }

    @Override
    public String id() {
        return "tutorial";
    }

    @Override
    public void enable() {
        var raw = city.settings().raw();
        if (!raw.getBoolean("tutorial.attivo")) {
            return;
        }
        // Monete che servono per il primo lingotto: quelle del lingotto piu' la commissione del fabbro.
        var zecca = CitySettings.load(city.plugin(), "zecca.yml").raw();
        int perIngot = Math.max(1, zecca.getInt("monete-per-lingotto", 9));
        int fee = Math.max(0, Math.min(90, zecca.getInt("commissione-percento", 10)));
        needCoins = perIngot + (int) Math.ceil(perIngot * fee / 100.0);
        int forced = raw.getInt("tutorial.monete-richieste");
        if (forced > 0) {
            needCoins = forced;
        }
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("tutorial", this);
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 40L, 10L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        city.unbind("tutorial");
        for (Player player : Bukkit.getOnlinePlayers()) {
            hud.clearGuide(player.getUniqueId());
        }
        steps.clear();
        done.clear();
        hadIngots.clear();
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "tutorial-dati.yml");
    }

    private void load() {
        steps.clear();
        done.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file());
        for (String id : yaml.getStringList("fatto")) {
            try {
                done.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // voce non valida
            }
        }
        var section = yaml.getConfigurationSection("passo");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                try {
                    steps.put(UUID.fromString(id), Step.valueOf(section.getString(id, "LAVORO")));
                } catch (IllegalArgumentException ignored) {
                    // voce non valida
                }
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<String> finished = new ArrayList<>();
        done.forEach(id -> finished.add(id.toString()));
        yaml.set("fatto", finished);
        steps.forEach((id, step) -> yaml.set("passo." + id, step.name()));
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare tutorial-dati.yml: " + exception.getMessage());
        }
    }

    // ---- messaggi ----

    private void tell(Player player, String text) {
        city.send(player, "role-info", Placeholder.unparsed("msg", text));
    }

    // ---- eventi ----

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (done.contains(player.getUniqueId())) {
            return;
        }
        boolean first = !steps.containsKey(player.getUniqueId());
        steps.putIfAbsent(player.getUniqueId(), Step.LAVORO);
        if (first) {
            save();
            Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
                if (player.isOnline()) {
                    player.sendMessage(SmallCapsText.of(MM.deserialize(
                            "<gold>Benvenuto a Scirocca! <gray>Segui il pannello a destra: ti guida passo passo, e la "
                                    + "<white>freccia in alto<gray> ti indica dove andare.")));
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
                }
            }, 60L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hadIngots.remove(event.getPlayer().getUniqueId());
        hud.clearGuide(event.getPlayer().getUniqueId());
    }

    // ---- avanzamento ----

    private void tick() {
        boolean evaluate = ++rounds % 2 == 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (done.contains(id)) {
                continue;
            }
            Step step = steps.computeIfAbsent(id, k -> Step.LAVORO);
            if (evaluate) {
                step = advance(player, step);
                if (step == null) {
                    continue;
                }
            }
            show(player, step);
        }
    }

    /** Controlla se il passo e' compiuto. Torna il passo da mostrare, o null se il tutorial e' finito. */
    private Step advance(Player player, Step step) {
        UUID id = player.getUniqueId();
        int money = coins.count(player.getInventory(), false);
        int ingots = coins.count(player.getInventory(), true);
        Step next = step;
        switch (step) {
            case LAVORO -> {
                if (TUTORIAL_JOBS.contains(jobs.of(id).id())) {
                    giveKit(player);
                    next = Step.GUADAGNA;
                    tell(player, "Ottimo! Ora vai a lavorare: ogni raccolto o pesce paga monete d'oro, che arrivano "
                            + "nell'inventario ogni minuto circa. Te ne servono " + needCoins + ".");
                }
            }
            case GUADAGNA -> {
                if (ingots > 0) {
                    next = Step.DEPOSITA;
                } else if (money >= needCoins) {
                    next = Step.FORGIA;
                    tell(player, "Hai abbastanza monete! Vai dal fabbro: tieni le monete in mano e fai clic destro "
                            + "sull'incudine vicino a lui. Diventeranno un lingotto forgiato (denaro vero).");
                }
            }
            case FORGIA -> {
                if (ingots > 0) {
                    next = Step.DEPOSITA;
                } else if (money < needCoins) {
                    next = Step.GUADAGNA;
                }
            }
            case DEPOSITA -> {
                if (ingots > 0) {
                    hadIngots.add(id);
                    if (next != step) {
                        tell(player, "Hai il tuo primo lingotto! Scrivi /deposita: diventa denaro sul tuo conto.");
                    }
                } else if (hadIngots.contains(id)) {
                    finish(player);
                    return null;
                }
            }
            default -> { }
        }
        if (next != step) {
            steps.put(id, next);
            save();
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            if (next == Step.DEPOSITA && ingots > 0) {
                hadIngots.add(id);
                tell(player, "Hai il tuo primo lingotto! Scrivi /deposita: diventa denaro sul tuo conto.");
            }
        }
        return next;
    }

    private void giveKit(Player player) {
        String job = jobs.of(player.getUniqueId()).id();
        List<ItemStack> kit = new ArrayList<>();
        if (job.equals("pescatore")) {
            kit.add(new ItemStack(Material.FISHING_ROD));
        } else {
            kit.add(new ItemStack(Material.WOODEN_HOE));
            kit.add(new ItemStack(Material.WHEAT_SEEDS, 16));
        }
        for (ItemStack item : kit) {
            var left = player.getInventory().addItem(item);
            left.values().forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
        }
        tell(player, "Ti ho dato gli attrezzi del mestiere.");
    }

    private void finish(Player player) {
        UUID id = player.getUniqueId();
        done.add(id);
        steps.remove(id);
        hadIngots.remove(id);
        save();
        hud.clearGuide(id);
        player.showTitle(Title.title(SmallCapsText.of(MM.deserialize("<gold>Tutorial completato")),
                SmallCapsText.of(MM.deserialize("<gray>Ora conosci le basi: buon gioco!"))));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        tell(player, "Tutorial finito! Buon gioco a Scirocca!");
    }

    // ---- pannello e freccia ----

    private static Location nearest(List<Location> options, Location from) {
        Location best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Location option : options) {
            if (option.getWorld() != from.getWorld()) {
                continue;
            }
            double distance = option.distanceSquared(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = option;
            }
        }
        return best;
    }

    private Location target(Player player, Step step) {
        Location here = player.getLocation();
        switch (step) {
            case LAVORO -> {
                List<Location> spots = new ArrayList<>();
                for (String name : places.names(Places.JOB_NPC)) {
                    places.get(name).ifPresent(spots::add);
                }
                return nearest(spots, here);
            }
            case GUADAGNA -> {
                String job = jobs.of(player.getUniqueId()).id();
                String spot = job.equals("pescatore") ? SPOT_FISH : SPOT_FIELD;
                Location set = places.get(spot).orElse(null);
                if (set != null) {
                    return set;
                }
                return job.equals("pescatore") ? null : nearest(npcs.locations("contadino"), here);
            }
            case FORGIA -> {
                return nearest(npcs.locations("fabbro"), here);
            }
            case DEPOSITA -> {
                return nearest(npcs.locations("banchiere"), here);
            }
            default -> {
                return null;
            }
        }
    }

    private void show(Player player, Step step) {
        int number = step.ordinal() + 1;
        String title = "TUTORIAL " + number + "/" + Step.values().length;
        String first;
        String second;
        String job = jobs.of(player.getUniqueId()).id();
        int money = coins.count(player.getInventory(), false);
        switch (step) {
            case LAVORO -> {
                first = "SCEGLI UN LAVORO";
                second = "PESCATORE O COLTIVATORE";
            }
            case GUADAGNA -> {
                first = job.equals("pescatore") ? "VAI A PESCARE" : "COLTIVA IL CAMPO";
                second = "MONETE " + Math.min(money, needCoins) + "/" + needCoins;
            }
            case FORGIA -> {
                first = "VAI DAL FABBRO";
                second = "CLIC SULL'INCUDINE";
            }
            default -> {
                first = "DEPOSITA IN BANCA";
                second = "SCRIVI /DEPOSITA";
            }
        }
        Location goal = target(player, step);
        int arrow = -1;
        String distance = "";
        if (goal != null && goal.getWorld() == player.getWorld()) {
            Location here = player.getLocation();
            double dx = goal.getX() - here.getX();
            double dz = goal.getZ() - here.getZ();
            double meters = Math.hypot(dx, dz);
            if (meters >= 5) {
                double toTarget = Math.toDegrees(Math.atan2(-dx, dz));
                double relative = ((toTarget - here.getYaw()) % 360 + 540) % 360 - 180;
                arrow = Math.floorMod((int) Math.round(relative / 45.0), 8);
                distance = Math.round(meters) + " M";
            }
        }
        hud.showGuide(player.getUniqueId(), title, first, second, arrow, distance);
    }

    // ---- comando ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission(City.ADMIN);
        if (sub.isEmpty()) {
            if (!(sender instanceof Player player)) {
                city.send(sender, "role-info", Placeholder.unparsed("msg", "Solo in gioco."));
                return true;
            }
            if (done.contains(player.getUniqueId())) {
                tell(player, "Hai gia' completato il tutorial.");
            } else {
                tell(player, "Passo " + (steps.getOrDefault(player.getUniqueId(), Step.LAVORO).ordinal() + 1) + " di "
                        + Step.values().length + ": segui il pannello a destra e la freccia in alto.");
            }
            return true;
        }
        if (!admin) {
            city.send(sender, "no-permission");
            return true;
        }
        switch (sub) {
            case "punto" -> {
                if (!(sender instanceof Player player) || args.length < 2
                        || !(args[1].equalsIgnoreCase("pesca") || args[1].equalsIgnoreCase("campo"))) {
                    city.send(sender, "role-err", Placeholder.unparsed("msg", "Uso: /tutorial punto <pesca|campo> (nel posto dove sei)"));
                    return true;
                }
                places.set(args[1].equalsIgnoreCase("pesca") ? SPOT_FISH : SPOT_FIELD, player.getLocation());
                tell(player, "Punto " + args[1].toLowerCase(Locale.ROOT) + " salvato qui: la freccia del tutorial lo indichera'.");
            }
            case "salta", "riavvia" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1])
                        : sender instanceof Player p ? p : null;
                if (target == null) {
                    city.send(sender, "role-err", Placeholder.unparsed("msg", "Uso: /tutorial " + sub + " [nick] (giocatore online)"));
                    return true;
                }
                UUID id = target.getUniqueId();
                if (sub.equals("salta")) {
                    done.add(id);
                    steps.remove(id);
                    hud.clearGuide(id);
                    city.send(sender, "role-info", Placeholder.unparsed("msg", "Tutorial saltato per " + target.getName() + "."));
                } else {
                    done.remove(id);
                    hadIngots.remove(id);
                    steps.put(id, Step.LAVORO);
                    city.send(sender, "role-info", Placeholder.unparsed("msg", "Tutorial riavviato per " + target.getName() + "."));
                }
                save();
            }
            default -> city.send(sender, "role-err", Placeholder.unparsed("msg",
                    "Uso: /tutorial | punto <pesca|campo> | salta [nick] | riavvia [nick]"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return City.matching(List.of("punto", "salta", "riavvia"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("punto")) {
            return City.matching(List.of("pesca", "campo"), args[1]);
        }
        if (args.length == 2) {
            return City.playerNames(sender, args[1]);
        }
        return List.of();
    }
}
