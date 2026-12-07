package it.adryh.scirocca.core.hud;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankTransferEvent;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCaps;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.gang.Gang;
import it.adryh.scirocca.core.gang.GangRules;
import it.adryh.scirocca.core.gang.GangService;
import it.adryh.scirocca.core.hud.HudCanvas.Icon;
import it.adryh.scirocca.core.roles.Coins;
import it.adryh.scirocca.core.hud.HudCanvas.Pill;
import it.adryh.scirocca.core.hud.HudCanvas.Run;
import it.adryh.scirocca.core.hud.HudCanvas.Text;
import it.adryh.scirocca.core.hud.HudCanvas.Tint;
import it.adryh.scirocca.core.jobs.Job;
import it.adryh.scirocca.core.jobs.JobService;
import it.adryh.scirocca.core.world.RegionModule;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * HUD in alto a destra, barre sopra la hotbar, tablist, icona del ruolo sopra la testa e in chat.
 * Le barre si aggiornano di continuo, il resto a intervalli regolari.
 */
public final class HudModule implements SciroccaModule, Listener {

    private static final String TEAM_PREFIX = "sc_";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALY);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALY);
    /** Ogni quanti aggiornamenti si rileggono i saldi, oltre alle notifiche di trasferimento. */
    private static final int BALANCE_REFRESH_EVERY = 15;
    private static final long BARS_PERIOD_TICKS = 2;

    private static final NamespacedKey AMMO_LEFT =
            new NamespacedKey("weaponmechanics", "ammo-left");

    private final City city;
    private final JobService jobs;
    private final GangService gangs;
    private final RegionModule regions;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<UUID, BossBar> screens = new HashMap<>();
    private final Map<UUID, Component> corners = new HashMap<>();
    /** Pannello del tutorial (destra) e freccia (centro in alto), scritti dal TutorialModule. */
    private final Map<UUID, Component> guides = new HashMap<>();
    /** Righe di stato a destra (prigione, monete, obiettivo, casa, cavalcatura), solo quando servono. */
    private final Map<UUID, Component> statuses = new HashMap<>();
    private final Coins coins;
    private java.util.function.ToLongFunction<UUID> jailSource = id -> 0;
    private java.util.function.ToLongFunction<UUID> rentSource = id -> -1;
    private java.util.function.Function<UUID, Ride> rideSource = id -> null;
    private java.util.function.Function<UUID, Goal> goalSource = id -> null;

    /** La cavalcatura in uso: nome e fine del noleggio (0 = di proprieta'). */
    public record Ride(String name, long endsAt) { }

    /** L'obiettivo del mestiere: che cosa si conta, quanti fatti, su quanti. */
    public record Goal(String verb, int done, int size) { }

    public void setJailSource(java.util.function.ToLongFunction<UUID> source) {
        this.jailSource = source;
    }

    public void setRentSource(java.util.function.ToLongFunction<UUID> source) {
        this.rentSource = source;
    }

    public void setRideSource(java.util.function.Function<UUID, Ride> source) {
        this.rideSource = source;
    }

    public void setGoalSource(java.util.function.Function<UUID, Goal> source) {
        this.goalSource = source;
    }
    /** Data, banca e lavoro in alto al centro: si rifanno a ogni aggiornamento lento. */
    private final Map<UUID, Component> tops = new HashMap<>();
    /** Letta dal thread della chat: deve essere concorrente. */
    private final Map<UUID, Component> badges = new ConcurrentHashMap<>();
    /** Grado staff (permesso scirocca.tag.ID, dal piu' alto): colore del nome e targhetta. */
    private static final Map<String, String> STAFF = new LinkedHashMap<>();
    /** Suffissi speciali (permesso scirocca.suffix.ID), mostrati solo in chat e tab. */
    private static final List<String> SUFFIXES = List.of("youtuber", "media", "partner");
    /** Gradi VIP (permesso scirocca.vip.ID): icona dopo il nome, prima del suffisso speciale. */
    private static final List<String> VIPS = List.of("rubino", "smeraldo", "zaffiro", "ametista", "platino", "oro", "argento", "bronzo");
    /** Rank di corte il cui nome e' colorato come la targhetta. */
    private static final Set<String> NOBLE = Set.of("re", "regina", "principe", "duca", "conte", "barone", "lord");

    static {
        STAFF.put("founder", "#FFB62E");
        STAFF.put("owner", "#E03A3A");
        STAFF.put("sradmin", "#D645A8");
        STAFF.put("admin", "#3B7CF0");
        STAFF.put("srmod", "#1FBFB0");
        STAFF.put("mod", "#45C455");
        STAFF.put("helper", "#58C7F5");
        STAFF.put("trainee", "#B5BCC6");
    }

    /** Targhetta staff, suffisso e colore del nome, per la chat (thread diverso: mappe concorrenti). */
    private final Map<UUID, Component> staffBadges = new ConcurrentHashMap<>();
    private final Map<UUID, Component> suffixes = new ConcurrentHashMap<>();
    private final Map<UUID, TextColor> nameColors = new ConcurrentHashMap<>();
    private BukkitTask ticker;
    private BukkitTask barsTicker;
    private ZoneId zone = ZoneId.systemDefault();
    private int updates;

    public HudModule(City city, JobService jobs, GangService gangs, RegionModule regions) {
        this.coins = new Coins(city.plugin());
        this.city = city;
        this.jobs = jobs;
        this.gangs = gangs;
        this.regions = regions;
    }

    @Override
    public String id() {
        return "hud";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("bank", "lavori");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        String configured = city.settings().text("hud.fuso-orario");
        try {
            zone = ZoneId.of(configured);
        } catch (DateTimeException e) {
            city.plugin().getLogger().warning("hud.fuso-orario non valido: " + configured);
        }
        long period = Math.max(1, city.settings().number("hud.aggiorna-secondi")) * 20L;
        ticker = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::update, 20, period);
        barsTicker = Bukkit.getScheduler().runTaskTimer(
                city.plugin(), this::updateBars, 21, BARS_PERIOD_TICKS);
        Bukkit.getOnlinePlayers().forEach(player -> refreshBalance(player.getUniqueId()));
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        if (barsTicker != null) {
            barsTicker.cancel();
            barsTicker = null;
        }
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            BossBar screen = screens.get(player.getUniqueId());
            if (screen != null) {
                player.hideBossBar(screen);
            }
            if (boards.containsKey(player.getUniqueId())) {
                player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            if (city.settings().flag("hud.tab")) {
                player.playerListName(null);
                player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
            }
        }
        screens.clear();
        corners.clear();
        guides.clear();
        statuses.clear();
        tops.clear();
        boards.clear();
        balances.clear();
        badges.clear();
        staffBadges.clear();
        suffixes.clear();
        nameColors.clear();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        badges.put(player.getUniqueId(), JobService.badge(city.theme(), jobs.citizen()));
        refreshBalance(player.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        BossBar screen = screens.remove(player.getUniqueId());
        if (screen != null) {
            player.hideBossBar(screen);
        }
        corners.remove(player.getUniqueId());
        guides.remove(player.getUniqueId());
        statuses.remove(player.getUniqueId());
        tops.remove(player.getUniqueId());
        boards.remove(player.getUniqueId());
        balances.remove(player.getUniqueId());
        badges.remove(player.getUniqueId());
        staffBadges.remove(player.getUniqueId());
        suffixes.remove(player.getUniqueId());
        nameColors.remove(player.getUniqueId());
        String team = teamName(player);
        boards.values().forEach(board -> {
            Team existing = board.getTeam(team);
            if (existing != null) {
                existing.unregister();
            }
        });
    }

    @EventHandler
    public void onTransfer(BankTransferEvent event) {
        event.request().from().playerUuid().ifPresent(this::refreshBalance);
        event.request().to().playerUuid().ifPresent(this::refreshBalance);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!city.settings().flag("hud.chat")) {
            return;
        }
        UUID uuid = event.getPlayer().getUniqueId();
        Component badge = rankBadge(uuid);
        Component suffix = suffixes.getOrDefault(uuid, Component.empty());
        TextColor color = nameColors.get(uuid);
        event.renderer(ChatRenderer.viewerUnaware((source, displayName, message) -> {
            String character = it.adryh.scirocca.core.city.Identities.fullName(source.getUniqueId());
            // Nome e cognome col font normale di Minecraft: il maiuscoletto lo avrebbe reso strano.
            Component name = SmallCapsText.plain(Component.text(character != null ? character : source.getName()));
            if (color != null) {
                name = name.color(color);
            }
            return SmallCapsText.resolve(SmallCapsText.of(Component.empty().append(badge).append(city.messages().get("chat-line",
                    Placeholder.component("name", name.append(suffix)),
                    Placeholder.component("message", message)))));
        }));
    }

    private void refreshBalance(UUID uuid) {
        city.await(null, city.bank().find(AccountId.player(uuid)), account -> account.ifPresent(found -> {
            if (Bukkit.getPlayer(uuid) != null) {
                balances.put(uuid, found.balanceCents());
            }
        }));
    }

    private void update() {
        boolean refresh = ++updates % BALANCE_REFRESH_EVERY == 0;
        int police = jobs.policeOnDuty().size();
        int medics = jobs.onDuty(JobService.MEDIC).size();
        // Prima le icone di tutti: servono a ogni spettatore.
        for (Player player : Bukkit.getOnlinePlayers()) {
            badges.put(player.getUniqueId(), JobService.badge(city.theme(), publicJob(player)));
            refreshRank(player);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (refresh || !balances.containsKey(player.getUniqueId())) {
                refreshBalance(player.getUniqueId());
            }
            TagResolver values = values(player, police, medics);
            boolean corner = city.settings().flag("hud.schermo");
            if (corner) {
                corners.put(player.getUniqueId(), corner(player));
                statuses.put(player.getUniqueId(), status(player));
                tops.put(player.getUniqueId(), top(player));
            }
            if (corner || city.settings().flag("hud.barre")) {
                showScreen(player);
            }
            if (city.settings().flag("hud.nametag")) {
                Scoreboard board = boards.computeIfAbsent(player.getUniqueId(),
                        uuid -> Bukkit.getScoreboardManager().getNewScoreboard());
                updateNametags(board);
                if (player.getScoreboard() != board) {
                    player.setScoreboard(board);
                }
            }
            if (city.settings().flag("hud.tab")) {
                updateTab(player, values);
            }
        }
    }

    /** Il ruolo visibile agli altri: fuori servizio si è semplici cittadini. */
    /** Chi ha un grado staff mostra solo quello (niente targhetta del lavoro); gli altri il lavoro. */
    private Component rankBadge(UUID uuid) {
        Component staff = staffBadges.getOrDefault(uuid, Component.empty());
        return staff.equals(Component.empty()) ? badges.getOrDefault(uuid, Component.empty()) : staff;
    }

    /**
     * Vero solo se il permesso e' assegnato davvero (da un gruppo LuckPerms): un op non riceve nessun grado
     * da solo, perche' per lui ogni permesso non definito varrebbe vero.
     */
    private static boolean granted(Player player, String node) {
        return player.isPermissionSet(node) && player.hasPermission(node);
    }

    /** Staff, suffisso e colore del nome: lo staff col colore del grado, la corte col colore del rank. */
    private void refreshRank(Player player) {
        UUID uuid = player.getUniqueId();
        Component staff = Component.empty();
        TextColor color = null;
        for (Map.Entry<String, String> entry : STAFF.entrySet()) {
            if (granted(player, "scirocca.tag." + entry.getKey())) {
                staff = city.theme().icon("ruolo_staff_" + entry.getKey()).orElse(Component.empty());
                color = TextColor.fromHexString(entry.getValue());
                break;
            }
        }
        Component suffix = Component.empty();
        for (String id : VIPS) {
            if (granted(player, "scirocca.vip." + id)) {
                suffix = city.theme().glyph("vip_" + id)
                        .map(glyph -> (Component) Component.text(" ").append(glyph)).orElse(Component.empty());
                break;
            }
        }
        for (String id : SUFFIXES) {
            if (granted(player, "scirocca.suffix." + id)) {
                Component special = city.theme().glyph("ruolo_tag_" + id)
                        .map(glyph -> (Component) Component.text(" ").append(glyph)).orElse(Component.empty());
                suffix = suffix.append(special);
                break;
            }
        }
        if (color == null) {
            Job job = publicJob(player);
            if (NOBLE.contains(job.id())) {
                color = TextColor.fromHexString(job.color());
            }
        }
        staffBadges.put(uuid, staff);
        suffixes.put(uuid, suffix);
        if (color == null) {
            nameColors.remove(uuid);
        } else {
            nameColors.put(uuid, color);
        }
    }

    private Job publicJob(Player player) {
        return jobs.isOnDuty(player.getUniqueId()) ? jobs.of(player.getUniqueId()) : jobs.citizen();
    }

    /** I valori disponibili in tab-header e tab-footer. */
    private TagResolver values(Player player, int police, int medics) {
        Job job = jobs.of(player.getUniqueId());
        Long balance = balances.get(player.getUniqueId());
        return TagResolver.resolver(
                Placeholder.unparsed("player", player.getName()),
                Placeholder.component("badge", JobService.badge(city.theme(), job)),
                Placeholder.component("job", city.theme().render("<" + job.color() + "><name>",
                        Placeholder.unparsed("name", job.name()))),
                Placeholder.unparsed("balance", balance == null ? "…" : Money.format(balance)),
                Placeholder.unparsed("police", Integer.toString(police)),
                Placeholder.unparsed("medics", Integer.toString(medics)),
                Placeholder.unparsed("online", Integer.toString(Bukkit.getOnlinePlayers().size())),
                Placeholder.unparsed("ping", Integer.toString(player.getPing())));
    }

    /**
     * La HUD: il testo di una barra del boss resa invisibile. La resource pack ne porta una
     * parte nell'angolo in alto a destra e una sopra la hotbar.
     */
    private void showScreen(Player player) {
        Component content = Component.empty()
                .append(corners.getOrDefault(player.getUniqueId(), Component.empty()))
                .append(guides.getOrDefault(player.getUniqueId(), Component.empty()))
                .append(statuses.getOrDefault(player.getUniqueId(), Component.empty()))
                .append(tops.getOrDefault(player.getUniqueId(), Component.empty()))
                .append(bars(player))
                .append(place(player));
        BossBar bar = screens.get(player.getUniqueId());
        if (bar == null) {
            // Il giallo è il colore reso trasparente dalla resource pack.
            bar = BossBar.bossBar(content, 0, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            screens.put(player.getUniqueId(), bar);
            player.showBossBar(bar);
        } else {
            // Se non è cambiato niente non parte nessun pacchetto.
            bar.name(content);
        }
    }


    /**
     * Il pannello del tutorial: tre righe a destra (titolo, cosa fare, dettaglio) e, se {@code arrow} e' da 0 a 7,
     * una freccia al centro sotto la riga in alto con la distanza (0 = avanti, poi in senso orario).
     */
    public void showGuide(UUID id, String title, String first, String second, int arrow, String distance) {
        int width = 124;
        Component content = Component.empty();
        content = content.append(runs(HudCanvas.row(HudCanvas.Icon.GUIDE, List.of(new Text(title, Tint.GIALLO)), width),
                Key.key("scirocca", "hud_2")));
        content = content.append(runs(HudCanvas.row(null, List.of(new Text(first, Tint.WHITE)), width + 11),
                Key.key("scirocca", "hud_3")));
        if (second != null && !second.isEmpty()) {
            content = content.append(runs(HudCanvas.row(null, List.of(new Text(second, Tint.GRAY)), width + 11),
                    Key.key("scirocca", "hud_4")));
        }
        if (arrow >= 0) {
            List<Text> label = distance == null || distance.isEmpty() ? List.of(new Text("VAI", Tint.WHITE))
                    : List.of(new Text(distance, Tint.WHITE));
            Key font = Key.key("scirocca", "hud_1");
            for (Run run : HudCanvas.centered(HudCanvas.Icon.arrow(arrow), label)) {
                content = content.append(glyphs(run, font, run.tint().centerMarker()));
            }
        }
        guides.put(id, content);
        refreshNow(id);
    }

    /** Toglie il pannello del tutorial. */
    public void clearGuide(UUID id) {
        if (guides.remove(id) != null) {
            refreshNow(id);
        }
    }

    private void refreshNow(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null && screens.containsKey(id)) {
            showScreen(player);
        }
    }

    private static Component runs(List<Run> runs, Key font) {
        Component result = Component.empty();
        for (Run run : runs) {
            result = result.append(glyphs(run, font, run.tint().marker()));
        }
        return result;
    }

    /** Aggiornamento veloce: vita e colpi devono seguire il gioco. */
    private void updateBars() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (screens.containsKey(player.getUniqueId())) {
                showScreen(player);
            }
        }
    }

    /** In alto al centro, affiancati: data e ora, banca e lavoro. */
    private Component top(Player player) {
        ZonedDateTime now = ZonedDateTime.now(zone);
        Job job = jobs.of(player.getUniqueId());
        boolean onDuty = jobs.isOnDuty(player.getUniqueId());
        Long balance = balances.get(player.getUniqueId());
        List<Text> work = onDuty
                ? List.of(new Text(city.messages().raw("hud-screen-duty") + " ", Tint.GREEN),
                        new Text(job.name(), Tint.WHITE))
                : List.of(new Text(job.name(), Tint.WHITE));
        List<Pill> pills = List.of(
                new Pill(Icon.CLOCK, List.of(new Text(DATE.format(now).replace(".", "") + "  ", Tint.GRAY),
                        new Text(TIME.format(now), Tint.WHITE))),
                new Pill(Icon.BANK, List.of(new Text(balance == null ? "..." : compact(balance), Tint.WHITE))),
                new Pill(onDuty ? Icon.DUTY : Icon.JOB, work));
        Key font = Key.key("scirocca", "hud_0");
        Component top = Component.empty();
        for (Run run : HudCanvas.group(pills)) {
            top = top.append(glyphs(run, font, run.tint().centerMarker()));
        }
        return top;
    }

    /** In alto a destra, sotto la riga principale e solo per chi è in un clan: nome e grado. */
    private Component corner(Player player) {
        MemberRow member = gangs.member(player.getUniqueId()).orElse(null);
        Gang gang = member == null ? null : gangs.gang(member.gangId()).orElse(null);
        if (gang == null) {
            return Component.empty();
        }
        List<Text> crew = List.of(new Text(GangRules.rankName(member.rank()) + " ", Tint.GRAY),
                new Text(gang.name(), Tint.valueOf(gang.color().name())));
        Key font = Key.key("scirocca", "hud_1");
        Component corner = Component.empty();
        for (Run run : HudCanvas.row(Icon.CLAN, crew, 0)) {
            corner = corner.append(glyphs(run, font, run.tint().marker()));
        }
        return corner;
    }


    private static String span(long millis) {
        long minutes = (millis + 59_999) / 60_000;
        if (millis < 60_000) {
            return Math.max(1, (millis + 999) / 1000) + " S";
        }
        if (minutes < 60) {
            return minutes + " MIN";
        }
        long hours = (millis + 3_599_999) / 3_600_000;
        if (hours < 48) {
            return hours + " ORE";
        }
        return (millis + 86_399_999) / 86_400_000 + " GIORNI";
    }

    /**
     * Le righe sotto il clan, solo quando servono: pena in prigione, monete in tasca, obiettivo del mestiere,
     * affitto della casa, cavalcatura. Col tutorial attivo scendono sotto il suo pannello.
     */
    private Component status(Player player) {
        UUID id = player.getUniqueId();
        // Col pannello del tutorial a destra (righe 2-4) lo stato scende sotto, con al massimo due righe.
        boolean tutorial = guides.containsKey(id);
        List<Object[]> lines = new ArrayList<>();
        long jail = jailSource.applyAsLong(id);
        if (jail > 0) {
            lines.add(new Object[] {Icon.PRISON, "IN PRIGIONE " + span(jail), Tint.ROSSO});
        }
        int money = coins.count(player.getInventory(), false);
        if (money > 0) {
            lines.add(new Object[] {Icon.COIN, "MONETE " + money, Tint.GIALLO});
        }
        Goal goal = goalSource.apply(id);
        if (goal != null && goal.size() > 0) {
            lines.add(new Object[] {Icon.GOAL, goal.verb() + " " + goal.done() + "/" + goal.size(), Tint.VERDE});
        }
        long rent = rentSource.applyAsLong(id);
        if (rent >= 0) {
            lines.add(new Object[] {Icon.HOME, "CASA " + span(rent), rent < 86_400_000L ? Tint.ROSSO : Tint.ARANCIO});
        }
        Ride ride = rideSource.apply(id);
        if (ride != null) {
            String name = ride.name().length() > 12 ? ride.name().substring(0, 12) : ride.name();
            lines.add(new Object[] {Icon.MOUNT, ride.endsAt() > 0
                    ? name + " " + span(Math.max(0, ride.endsAt() - System.currentTimeMillis())) : name, Tint.AZZURRO});
        }
        Component result = Component.empty();
        int first = tutorial ? 5 : 2;
        for (int i = 0; i < lines.size() && i < 7 - first; i++) {
            Object[] line = lines.get(i);
            result = result.append(runs(HudCanvas.row((Icon) line[0], List.of(new Text((String) line[1], (Tint) line[2])), 96),
                    Key.key("scirocca", "hud_" + (first + i))));
        }
        return result;
    }

    /** Sopra le barre, al centro: una puntina e il nome della regione in cui si trova il giocatore. */
    private Component place(Player player) {
        if (!city.settings().flag("hud.luogo")) {
            return Component.empty();
        }
        List<Text> texts = List.of(new Text(regions.nameAt(player.getLocation()), Tint.WHITE));
        Key font = Key.key("scirocca", "hud_luogo");
        Component line = Component.empty();
        for (Run run : HudCanvas.centered(Icon.PIN, texts)) {
            line = line.append(glyphs(run, font, run.tint().bottomMarker()));
        }
        return line;
    }

    /** Vita, armatura, cibo e colpi: solo dove il gioco mostrerebbe i cuori. */
    private Component bars(Player player) {
        GameMode mode = player.getGameMode();
        if (!city.settings().flag("hud.barre")
                || (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE)) {
            return Component.empty();
        }
        Key font = Key.key("scirocca", "hud_stats");
        Component bars = Component.empty();
        for (Run run : HudBars.compose(
                HudBars.healthBlocks(player.getHealth(), attribute(player, Attribute.MAX_HEALTH, 20)),
                (int) Math.round(attribute(player, Attribute.ARMOR, 0)),
                player.getFoodLevel(),
                ammo(player.getInventory().getItemInMainHand()))) {
            bars = bars.append(glyphs(run, font, run.tint().bottomMarker()));
        }
        return bars;
    }

    private static double attribute(Player player, Attribute attribute, double fallback) {
        AttributeInstance instance = player.getAttribute(attribute);
        return instance == null ? fallback : instance.getValue();
    }

    /** I colpi nel caricatore, che WeaponMechanics salva sull'oggetto; -1 se non è un'arma. */
    private static int ammo(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return -1;
        }
        Integer left = meta.getPersistentDataContainer().get(AMMO_LEFT, PersistentDataType.INTEGER);
        return left == null ? -1 : left;
    }

    private static Component glyphs(Run run, Key font, int color) {
        return Component.text(run.glyphs())
                .font(font)
                .color(TextColor.color(color))
                .shadowColor(ShadowColor.none());
    }

    /** Senza i centesimi quando sono zero: 5.160 €. */
    private static String compact(long cents) {
        String formatted = Money.format(cents);
        return cents % 100 == 0 ? formatted.replace(",00 €", " €") : formatted;
    }

    /** Una squadra per giocatore, solo per mettere l'icona davanti al nome sopra la testa. */
    private void updateNametags(Scoreboard board) {
        for (Player target : Bukkit.getOnlinePlayers()) {
            String name = teamName(target);
            Team team = board.getTeam(name);
            if (team == null) {
                team = board.registerNewTeam(name);
                team.color(NamedTextColor.WHITE);
                team.addEntry(target.getName());
            }
            Component badge = badges.getOrDefault(target.getUniqueId(), Component.empty());
            if (!badge.equals(team.prefix())) {
                team.prefix(badge);
            }
        }
    }

    private static String teamName(Player player) {
        return TEAM_PREFIX + player.getUniqueId().toString().replace("-", "");
    }

    private void updateTab(Player player, TagResolver values) {
        // Una riga vuota sotto la testata e una sopra il piè di pagina: i giocatori non restano appiccicati.
        Component blank = Component.text(" ");
        // Righe vuote in cima: abbassano la lista sotto l'HUD in alto (hud.tab-righe-sopra in citta.yml).
        var raw = city.settings().raw();
        int above = raw.contains("hud.tab-righe-sopra") ? Math.max(0, Math.min(10, raw.getInt("hud.tab-righe-sopra"))) : 3;
        Component top = Component.empty();
        for (int i = 0; i < above; i++) {
            top = top.append(blank).append(Component.newline());
        }
        player.sendPlayerListHeaderAndFooter(
                top.append(city.messages().chat("tab-header", values)).append(Component.newline()).append(blank),
                blank.append(Component.newline()).append(city.messages().chat("tab-footer", values)));
        // L'appartenenza a una gang non è pubblica: in lista compare solo il ruolo.
        TextColor nameColor = nameColors.get(player.getUniqueId());
        player.playerListName(Component.empty()
                .append(rankBadge(player.getUniqueId()))
                .append(Component.text(SmallCaps.of(player.getName()),
                        nameColor != null ? nameColor : NamedTextColor.WHITE))
                .append(suffixes.getOrDefault(player.getUniqueId(), Component.empty())));
    }
}
