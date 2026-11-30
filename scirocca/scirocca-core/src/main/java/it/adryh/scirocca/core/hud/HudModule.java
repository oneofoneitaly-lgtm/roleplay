package it.adryh.scirocca.core.hud;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankTransferEvent;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.gang.Gang;
import it.adryh.scirocca.core.gang.GangRules;
import it.adryh.scirocca.core.gang.GangService;
import it.adryh.scirocca.core.hud.HudCanvas.Icon;
import it.adryh.scirocca.core.hud.HudCanvas.Run;
import it.adryh.scirocca.core.hud.HudCanvas.Text;
import it.adryh.scirocca.core.hud.HudCanvas.Tint;
import it.adryh.scirocca.core.jobs.Job;
import it.adryh.scirocca.core.jobs.JobService;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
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
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * HUD in alto a destra, tablist, icona del ruolo sopra la testa e in chat.
 * Tutto si aggiorna a intervalli regolari.
 */
public final class HudModule implements SciroccaModule, Listener {

    private static final String TEAM_PREFIX = "sc_";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALY);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALY);
    /** Ogni quanti aggiornamenti si rileggono i saldi, oltre alle notifiche di trasferimento. */
    private static final int BALANCE_REFRESH_EVERY = 15;

    private final City city;
    private final JobService jobs;
    private final GangService gangs;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<UUID, BossBar> screens = new HashMap<>();
    /** Letta dal thread della chat: deve essere concorrente. */
    private final Map<UUID, Component> badges = new ConcurrentHashMap<>();
    private BukkitTask ticker;
    private ZoneId zone = ZoneId.systemDefault();
    private int updates;

    public HudModule(City city, JobService jobs, GangService gangs) {
        this.city = city;
        this.jobs = jobs;
        this.gangs = gangs;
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
        Bukkit.getOnlinePlayers().forEach(player -> refreshBalance(player.getUniqueId()));
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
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
        boards.clear();
        balances.clear();
        badges.clear();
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
        boards.remove(player.getUniqueId());
        balances.remove(player.getUniqueId());
        badges.remove(player.getUniqueId());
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
        Component badge = badges.getOrDefault(event.getPlayer().getUniqueId(), Component.empty());
        event.renderer(ChatRenderer.viewerUnaware((source, displayName, message) ->
                Component.empty().append(badge).append(city.messages().get("chat-line",
                        Placeholder.component("name", Component.text(source.getName())),
                        Placeholder.component("message", message)))));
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
        int police = jobs.onDuty(JobService.POLICE).size();
        int medics = jobs.onDuty(JobService.MEDIC).size();
        // Prima le icone di tutti: servono a ogni spettatore.
        for (Player player : Bukkit.getOnlinePlayers()) {
            badges.put(player.getUniqueId(), JobService.badge(city.theme(), publicJob(player)));
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (refresh || !balances.containsKey(player.getUniqueId())) {
                refreshBalance(player.getUniqueId());
            }
            TagResolver values = values(player, police, medics);
            if (city.settings().flag("hud.schermo")) {
                updateScreen(player);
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
    private Job publicJob(Player player) {
        return jobs.isOnDuty(player.getUniqueId()) ? jobs.of(player.getUniqueId()) : jobs.citizen();
    }

    /** I valori disponibili in tab-header e tab-footer. */
    private TagResolver values(Player player, int police, int medics) {
        Job job = jobs.of(player.getUniqueId());
        Long balance = balances.get(player.getUniqueId());
        return TagResolver.resolver(
                Placeholder.unparsed("player", player.getName()),
                Placeholder.component("badge", city.theme().icon(job.icon()).orElse(Component.empty())),
                Placeholder.component("job", city.theme().render("<" + job.color() + "><name>",
                        Placeholder.unparsed("name", job.name()))),
                Placeholder.unparsed("balance", balance == null ? "…" : Money.format(balance)),
                Placeholder.unparsed("police", Integer.toString(police)),
                Placeholder.unparsed("medics", Integer.toString(medics)),
                Placeholder.unparsed("online", Integer.toString(Bukkit.getOnlinePlayers().size())),
                Placeholder.unparsed("ping", Integer.toString(player.getPing())));
    }

    /**
     * La HUD: il testo di una barra del boss resa invisibile. La resource pack lo porta
     * nell'angolo in alto a destra.
     */
    private void updateScreen(Player player) {
        Component content = screen(player);
        BossBar bar = screens.get(player.getUniqueId());
        if (bar == null) {
            // Il giallo è il colore reso trasparente dalla resource pack.
            bar = BossBar.bossBar(content, 0, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            screens.put(player.getUniqueId(), bar);
            player.showBossBar(bar);
        } else {
            bar.name(content);
        }
    }

    /** Dall'alto: banca, lavoro, gang, cittadini in linea, data e ora. */
    private Component screen(Player player) {
        Job job = jobs.of(player.getUniqueId());
        boolean onDuty = jobs.isOnDuty(player.getUniqueId());
        Long balance = balances.get(player.getUniqueId());
        MemberRow member = gangs.member(player.getUniqueId()).orElse(null);
        Gang gang = member == null ? null : gangs.gang(member.gangId()).orElse(null);
        ZonedDateTime now = ZonedDateTime.now(zone);

        List<Text> work = onDuty
                ? List.of(new Text(city.messages().raw("hud-screen-duty") + " ", Tint.GREEN),
                        new Text(job.name(), Tint.WHITE))
                : List.of(new Text(job.name(), Tint.WHITE));
        List<Text> crew = gang == null
                ? List.of(new Text(city.messages().raw("hud-screen-no-gang"), Tint.GRAY))
                : List.of(new Text(GangRules.rankName(member.rank()) + " ", Tint.GRAY),
                        new Text(gang.name(), Tint.valueOf(gang.color().name())));

        Component screen = Component.empty();
        screen = screen.append(line(0, Icon.BANK, List.of(
                new Text(balance == null ? "..." : compact(balance), Tint.WHITE))));
        screen = screen.append(line(1, onDuty ? Icon.DUTY : Icon.JOB, work));
        screen = screen.append(line(2, Icon.GANG, crew));
        screen = screen.append(line(3, Icon.ONLINE, List.of(
                new Text(Integer.toString(Bukkit.getOnlinePlayers().size()), Tint.WHITE),
                new Text(" /" + Bukkit.getMaxPlayers(), Tint.GRAY))));
        return screen.append(line(4, Icon.CLOCK, List.of(
                new Text(DATE.format(now).replace(".", "") + "  ", Tint.GRAY),
                new Text(TIME.format(now), Tint.WHITE))));
    }

    /** Ogni riga ha il suo font, che la disegna alla giusta altezza. */
    private static Component line(int row, Icon icon, List<Text> texts) {
        Key font = Key.key("scirocca", "hud_" + row);
        Component line = Component.empty();
        for (Run run : HudCanvas.row(icon, texts)) {
            line = line.append(Component.text(run.glyphs())
                    .font(font)
                    .color(TextColor.color(run.tint().marker()))
                    .shadowColor(ShadowColor.none()));
        }
        return line;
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
        player.sendPlayerListHeaderAndFooter(
                city.messages().get("tab-header", values), city.messages().get("tab-footer", values));
        // L'appartenenza a una gang non è pubblica: in lista compare solo il ruolo.
        player.playerListName(Component.empty()
                .append(badges.getOrDefault(player.getUniqueId(), Component.empty()))
                .append(Component.text(player.getName(), NamedTextColor.WHITE)));
    }
}
