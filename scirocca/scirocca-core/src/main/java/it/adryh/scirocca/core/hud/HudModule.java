package it.adryh.scirocca.core.hud;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankTransferEvent;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.gang.Gang;
import it.adryh.scirocca.core.gang.GangService;
import it.adryh.scirocca.core.jobs.Job;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Scoreboard laterale, tablist, icona del ruolo sopra la testa e in chat.
 * Tutto si aggiorna a intervalli regolari.
 */
public final class HudModule implements SciroccaModule, Listener {

    private static final String OBJECTIVE = "scirocca";
    private static final String TEAM_PREFIX = "sc_";
    /** Righe della scoreboard, dall'alto: chiavi di messages.yml. */
    private static final List<String> LINES = List.of(
            "hud-space-top", "hud-name", "hud-job", "hud-duty", "hud-balance", "hud-gang",
            "hud-space-bottom", "hud-police", "hud-medics");
    /** Ogni quanti aggiornamenti si rileggono i saldi, oltre alle notifiche di trasferimento. */
    private static final int BALANCE_REFRESH_EVERY = 15;

    private final City city;
    private final JobService jobs;
    private final GangService gangs;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Map<UUID, Long> balances = new HashMap<>();
    /** Letta dal thread della chat: deve essere concorrente. */
    private final Map<UUID, Component> badges = new ConcurrentHashMap<>();
    private BukkitTask ticker;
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
            if (boards.containsKey(player.getUniqueId())) {
                player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            if (city.settings().flag("hud.tab")) {
                player.playerListName(null);
                player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
            }
        }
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
            boolean sidebar = city.settings().flag("hud.scoreboard");
            boolean nametag = city.settings().flag("hud.nametag");
            if (sidebar || nametag) {
                Scoreboard board = boards.computeIfAbsent(player.getUniqueId(),
                        uuid -> Bukkit.getScoreboardManager().getNewScoreboard());
                if (sidebar) {
                    updateSidebar(board, values);
                }
                if (nametag) {
                    updateNametags(board);
                }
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

    private TagResolver values(Player player, int police, int medics) {
        Job job = jobs.of(player.getUniqueId());
        Long balance = balances.get(player.getUniqueId());
        Gang gang = gangs.gangOf(player.getUniqueId()).orElse(null);
        return TagResolver.resolver(
                Placeholder.unparsed("player", player.getName()),
                Placeholder.component("badge", city.theme().icon(job.icon()).orElse(Component.empty())),
                Placeholder.component("job", city.theme().render("<" + job.color() + "><name>",
                        Placeholder.unparsed("name", job.name()))),
                Placeholder.component("duty", city.messages().get(
                        jobs.isOnDuty(player.getUniqueId()) ? "word-yes" : "word-no")),
                Placeholder.unparsed("balance", balance == null ? "…" : Money.format(balance)),
                Placeholder.unparsed("gang", gang == null ? "—" : gang.tag()),
                Placeholder.unparsed("police", Integer.toString(police)),
                Placeholder.unparsed("medics", Integer.toString(medics)),
                Placeholder.unparsed("online", Integer.toString(Bukkit.getOnlinePlayers().size())),
                Placeholder.unparsed("ping", Integer.toString(player.getPing())));
    }

    private void updateSidebar(Scoreboard board, TagResolver values) {
        Objective objective = board.getObjective(OBJECTIVE);
        if (objective == null) {
            objective = board.registerNewObjective(
                    OBJECTIVE, Criteria.DUMMY, city.messages().get("hud-title"));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
        }
        for (int i = 0; i < LINES.size(); i++) {
            Score score = objective.getScore("riga" + i);
            score.setScore(LINES.size() - i);
            score.customName(city.messages().get(LINES.get(i), values));
        }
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
