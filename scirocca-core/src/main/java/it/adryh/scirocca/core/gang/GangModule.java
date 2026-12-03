package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.GangRow;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.city.Places;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.gui.MenuListener;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * Le gang, un'attività secondaria: si gestiscono dai menu del contatto in città. L'appartenenza
 * non compare sopra la testa, in chat o nella lista dei giocatori.
 */
public final class GangModule implements SciroccaModule, Listener {

    private final City city;
    private final GangService gangs;
    private final Places places;
    private GangActions actions;
    private GangNpc npc;
    private GangMenus menus;
    private MenuListener menuListener;
    private boolean loaded;

    public GangModule(City city, GangService gangs, Places places) {
        this.city = city;
        this.gangs = gangs;
        this.places = places;
    }

    @Override
    public String id() {
        return "gang";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("bank");
    }

    @Override
    public void enable() {
        actions = new GangActions(city, gangs);
        npc = new GangNpc(city, places, this::useContact);
        menus = new GangMenus(city, gangs, actions, npc);
        menuListener = new MenuListener(city.plugin());
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        Bukkit.getPluginManager().registerEvents(menuListener, city.plugin());
        Bukkit.getPluginManager().registerEvents(npc, city.plugin());
        city.bind("gang", new PlayerCommand(city, this::command, this::complete));
        city.bind("gc", new PlayerCommand(city, this::chat));
        npc.start();
        city.await(null, city.database().query(connection -> new Stored(
                city.repository().loadGangs(connection),
                city.repository().loadGangColors(connection),
                city.repository().loadMembers(connection))), data -> {
            data.gangs().forEach(row -> gangs.put(new Gang(row.id(), row.name(), row.tag(),
                    GangColor.fromHex(data.colors().get(row.id())))));
            data.members().forEach(gangs::put);
            loaded = true;
        });
    }

    @Override
    public void disable() {
        MenuListener.closeAll();
        npc.stop();
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(menuListener);
        HandlerList.unregisterAll(npc);
        city.unbind("gang", "gc");
        gangs.clear();
        actions.clear();
        loaded = false;
    }

    /** Tasto destro sul contatto. */
    private void useContact(Player player) {
        if (!loaded) {
            city.send(player, "module-unavailable");
            return;
        }
        menus.open(player);
    }

    private void command(Player player, String[] args) {
        if (!loaded) {
            city.send(player, "module-unavailable");
            return;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(player);
            case "lista" -> list(player);
            case "accetta" -> actions.accept(player, () -> { });
            case "rifiuta" -> actions.decline(player);
            case "npc" -> contact(player, args);
            default -> city.send(player, npc.isPlaced() ? "gang-help" : "gang-help-no-npc");
        }
    }

    private List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            List<String> options = player.hasPermission(City.ADMIN)
                    ? List.of("info", "lista", "accetta", "rifiuta", "npc")
                    : List.of("info", "lista", "accetta", "rifiuta");
            return City.matching(options, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("npc") && player.hasPermission(City.ADMIN)) {
            return City.matching(List.of("qui", "rimuovi"), args[1]);
        }
        return List.of();
    }

    /** Lo staff sceglie dove sta il contatto. */
    private void contact(Player player, String[] args) {
        if (!player.hasPermission(City.ADMIN)) {
            city.send(player, "no-permission");
            return;
        }
        if (args.length > 1 && args[1].equalsIgnoreCase("rimuovi")) {
            npc.remove();
            city.send(player, "gang-npc-removed");
            return;
        }
        npc.place(player.getLocation());
        city.send(player, "gang-npc-placed");
    }

    private void info(Player player) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            city.send(player, "gang-none");
            return;
        }
        city.send(player, "gang-card", GangActions.gangName(gang),
                Placeholder.unparsed("tag", gang.tag()),
                Placeholder.unparsed("rank", GangRules.rankName(own.rank())));
        gangs.membersOf(gang.id()).forEach(row -> player.sendMessage(city.messages().chat("gang-member-line",
                Placeholder.unparsed("rank", GangRules.rankName(row.rank())),
                Placeholder.unparsed("player", row.name()))));
    }

    private void list(Player player) {
        if (gangs.all().isEmpty()) {
            city.send(player, "gang-list-empty");
        }
        gangs.all().forEach(gang -> player.sendMessage(city.messages().chat("gang-list-line",
                GangActions.gangName(gang), Placeholder.unparsed("tag", gang.tag()),
                Placeholder.unparsed("amount", Integer.toString(gangs.membersOf(gang.id()).size())))));
    }

    private void chat(Player player, String[] args) {
        MemberRow own = actions.require(player, GangRules.MEMBER).orElse(null);
        if (own == null) {
            return;
        }
        if (args.length == 0) {
            city.send(player, "gang-chat-usage");
            return;
        }
        Gang gang = gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        String text = String.join(" ", Arrays.asList(args));
        gangs.membersOf(gang.id()).forEach(row -> {
            Player online = Bukkit.getPlayer(row.uuid());
            if (online != null) {
                online.sendMessage(city.messages().chat("gang-chat-line",
                        Placeholder.unparsed("tag", gang.tag()),
                        Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("message", text)));
            }
        });
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (city.settings().flag("gang.fuoco-amico") || !(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player direct) {
            attacker = direct;
        } else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker != null && !attacker.equals(victim)
                && gangs.sameGang(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private record Stored(List<GangRow> gangs,
                          Map<String, String> colors, List<MemberRow> members) {
    }
}
