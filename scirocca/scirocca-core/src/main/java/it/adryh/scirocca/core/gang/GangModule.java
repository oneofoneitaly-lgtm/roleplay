package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.Account;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.GangRow;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.city.Places;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.city.Weapons;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** Gang con gradi, cassa comune, chat riservata e mercato nero. */
public final class GangModule implements SciroccaModule, Listener {

    private static final long INVITE_MILLIS = 60_000;

    private record Invite(String gangId, long expiresAt) {
    }

    private final City city;
    private final GangService gangs;
    private final Places places;
    private final Map<UUID, Invite> invites = new HashMap<>();
    /** Operazioni sulle gang in corso: una alla volta per persona. */
    private final Set<UUID> busy = new HashSet<>();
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
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("gang", new PlayerCommand(city, this::command, this::complete));
        city.bind("gc", new PlayerCommand(city, this::chat));
        city.await(null, city.database().query(connection -> Map.entry(
                city.repository().loadGangs(connection),
                city.repository().loadMembers(connection))), data -> {
            data.getKey().forEach(row -> gangs.put(new Gang(row.id(), row.name(), row.tag())));
            data.getValue().forEach(gangs::put);
            loaded = true;
        });
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind("gang", "gc");
        gangs.clear();
        invites.clear();
        busy.clear();
        loaded = false;
    }

    private void command(Player player, String[] args) {
        if (!loaded) {
            city.send(player, "module-unavailable");
            return;
        }
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(player);
            case "lista" -> list(player);
            case "crea" -> create(player, args);
            case "accetta" -> accept(player);
            case "invita" -> invite(player, args);
            case "lascia" -> leave(player);
            case "espelli" -> kick(player, args);
            case "promuovi" -> changeRank(player, args, GangRules.DEPUTY);
            case "degrada" -> changeRank(player, args, GangRules.MEMBER);
            case "deposita" -> money(player, args, true);
            case "preleva" -> money(player, args, false);
            case "sciogli" -> dissolve(player, args);
            case "armeria" -> blackMarket(player, args);
            case "mercatonero" -> setBlackMarket(player, args);
            default -> city.send(player, "gang-usage");
        }
    }

    private List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            return City.matching(List.of("info", "lista", "crea", "invita", "accetta", "lascia", "espelli",
                    "promuovi", "degrada", "deposita", "preleva", "sciogli", "armeria"), args[0]);
        }
        return City.playerNames(player, args[args.length - 1]);
    }

    /** La gang del giocatore, con il grado richiesto; avvisa se manca qualcosa. */
    private Optional<MemberRow> require(Player player, int minimumRank) {
        Optional<MemberRow> member = gangs.member(player.getUniqueId());
        if (member.isEmpty()) {
            city.send(player, "gang-none");
            return Optional.empty();
        }
        if (member.get().rank() < minimumRank) {
            city.send(player, "no-permission");
            return Optional.empty();
        }
        return member;
    }

    private static TagResolver gangName(Gang gang) {
        return Placeholder.unparsed("gang", gang.name());
    }

    private void announce(String gangId, String key, TagResolver... placeholders) {
        gangs.membersOf(gangId).forEach(row -> {
            Player online = Bukkit.getPlayer(row.uuid());
            if (online != null) {
                city.send(online, key, placeholders);
            }
        });
    }

    private void info(Player player) {
        Gang gang = gangs.gangOf(player.getUniqueId()).orElse(null);
        if (gang == null) {
            city.send(player, "gang-usage");
            return;
        }
        city.await(player, city.bank().find(gang.account()), account -> {
            city.send(player, "gang-info", gangName(gang), Placeholder.unparsed("tag", gang.tag()),
                    Placeholder.unparsed("balance",
                            Money.format(account.map(Account::balanceCents).orElse(0L))));
            gangs.membersOf(gang.id()).forEach(row -> player.sendMessage(city.messages().get("gang-member-line",
                    Placeholder.unparsed("rank", GangRules.rankName(row.rank())),
                    Placeholder.unparsed("player", row.name()))));
        });
    }

    private void list(Player player) {
        if (gangs.all().isEmpty()) {
            city.send(player, "gang-list-empty");
        }
        gangs.all().forEach(gang -> player.sendMessage(city.messages().get("gang-list-line",
                gangName(gang), Placeholder.unparsed("tag", gang.tag()),
                Placeholder.unparsed("amount", Integer.toString(gangs.membersOf(gang.id()).size())))));
    }

    private void create(Player player, String[] args) {
        if (args.length != 3) {
            city.send(player, "gang-create-usage");
            return;
        }
        String name = args[1];
        String tag = args[2].toUpperCase(Locale.ROOT);
        if (!GangRules.validName(name) || !GangRules.validTag(tag)) {
            city.send(player, "gang-create-usage");
            return;
        }
        if (gangs.member(player.getUniqueId()).isPresent()) {
            city.send(player, "gang-already");
            return;
        }
        if (gangs.taken(name, tag)) {
            city.send(player, "gang-taken");
            return;
        }
        if (!busy.add(player.getUniqueId())) {
            return;
        }
        Gang gang = new Gang(UUID.randomUUID().toString(), name, tag);
        long cost = city.settings().cents("gang.costo");
        TransferRequest fee = cost <= 0 ? null : TransferRequest.of(AccountId.player(player.getUniqueId()),
                AccountId.TREASURY, cost, TransactionType.FEE, "Fondazione gang " + name);
        MemberRow leader = new MemberRow(player.getUniqueId(), gang.id(), GangRules.LEADER, player.getName());

        // Cassa, pagamento, registrazione: se l'ultima fallisce la quota torna indietro.
        CompletableFuture<Boolean> founded = city.bank().openAccount(gang.account(), "Gang " + name)
                .thenCompose(account -> fee == null ? CompletableFuture.completedFuture(true)
                        : city.bank().transfer(fee).thenApply(result -> result.successful()))
                .thenCompose(paid -> {
                    if (!paid) {
                        return CompletableFuture.completedFuture(false);
                    }
                    return city.database().transaction(connection -> city.repository().createGang(
                                    connection, new GangRow(gang.id(), name, tag), leader))
                            .handle((ignored, error) -> error)
                            .thenCompose(error -> {
                                if (error == null) {
                                    return CompletableFuture.completedFuture(true);
                                }
                                CompletableFuture<?> refund = fee == null
                                        ? CompletableFuture.completedFuture(null)
                                        : city.bank().transfer(TransferRequest.of(AccountId.TREASURY,
                                                fee.from(), cost, TransactionType.FEE, "Rimborso gang"));
                                return refund.thenCompose(done -> CompletableFuture.<Boolean>failedFuture(error));
                            });
                });
        finish(player, founded, done -> {
            if (!done) {
                city.send(player, "bank-insufficient");
                return;
            }
            gangs.put(gang);
            gangs.put(leader);
            city.send(player, "gang-created", gangName(gang));
        });
    }

    /** Libera il blocco del giocatore e poi gestisce l'esito. */
    private <T> void finish(Player player, CompletableFuture<T> future, Consumer<T> then) {
        city.await(player, future.whenComplete((value, error) ->
                city.mainThread().execute(() -> busy.remove(player.getUniqueId()))), then);
    }

    private void invite(Player player, String[] args) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        if (own == null) {
            return;
        }
        if (args.length < 2) {
            city.send(player, "gang-usage");
            return;
        }
        Player target = city.onlinePlayer(player, args[1]);
        Gang gang = gangs.gang(own.gangId()).orElse(null);
        if (target == null || gang == null) {
            return;
        }
        if (gangs.member(target.getUniqueId()).isPresent()) {
            city.send(player, "gang-target-busy");
            return;
        }
        invites.put(target.getUniqueId(), new Invite(gang.id(), System.currentTimeMillis() + INVITE_MILLIS));
        city.send(target, "gang-invited", gangName(gang), Placeholder.unparsed("player", player.getName()));
        city.send(player, "gang-invite-sent", Placeholder.unparsed("player", target.getName()));
    }

    private void accept(Player player) {
        Invite invite = invites.remove(player.getUniqueId());
        Gang gang = invite == null ? null : gangs.gang(invite.gangId()).orElse(null);
        if (gang == null || invite.expiresAt() < System.currentTimeMillis()
                || gangs.member(player.getUniqueId()).isPresent()) {
            city.send(player, "gang-invite-none");
            return;
        }
        if (gangs.membersOf(gang.id()).size() >= city.settings().number("gang.membri-massimi")) {
            city.send(player, "gang-full");
            return;
        }
        if (!busy.add(player.getUniqueId())) {
            return;
        }
        MemberRow row = new MemberRow(player.getUniqueId(), gang.id(), GangRules.MEMBER, player.getName());
        finish(player, city.database().transaction(
                connection -> city.repository().saveMember(connection, row)), ignored -> {
            // La gang potrebbe essere stata sciolta durante la scrittura.
            if (gangs.gang(gang.id()).isEmpty()) {
                city.database().transaction(
                        connection -> city.repository().deleteMember(connection, row.uuid()));
                return;
            }
            gangs.put(row);
            announce(gang.id(), "gang-joined", Placeholder.unparsed("player", player.getName()));
        });
    }

    private void leave(Player player) {
        MemberRow own = require(player, GangRules.MEMBER).orElse(null);
        if (own == null) {
            return;
        }
        if (own.rank() == GangRules.LEADER) {
            city.send(player, "gang-leader-leave");
            return;
        }
        remove(player, own, () -> city.send(player, "gang-left"));
    }

    private void remove(Player author, MemberRow target, Runnable then) {
        city.await(author, city.database().transaction(
                connection -> city.repository().deleteMember(connection, target.uuid())), ignored -> {
            gangs.removeMember(target.uuid());
            then.run();
        });
    }

    private Optional<MemberRow> colleague(MemberRow own, String name) {
        return gangs.membersOf(own.gangId()).stream()
                .filter(row -> row.name().equalsIgnoreCase(name))
                .findFirst();
    }

    private void kick(Player player, String[] args) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        if (own == null) {
            return;
        }
        MemberRow target = args.length < 2 ? null : colleague(own, args[1]).orElse(null);
        if (target == null) {
            city.send(player, "gang-member-unknown");
            return;
        }
        if (!GangRules.canKick(own.rank(), target.rank())) {
            city.send(player, "no-permission");
            return;
        }
        remove(player, target, () -> {
            city.send(player, "gang-kicked", Placeholder.unparsed("player", target.name()));
            Player online = Bukkit.getPlayer(target.uuid());
            if (online != null) {
                city.send(online, "gang-left");
            }
        });
    }

    private void changeRank(Player player, String[] args, int rank) {
        MemberRow own = require(player, GangRules.LEADER).orElse(null);
        if (own == null) {
            return;
        }
        MemberRow target = args.length < 2 ? null : colleague(own, args[1]).orElse(null);
        if (target == null || target.rank() == GangRules.LEADER) {
            city.send(player, "gang-member-unknown");
            return;
        }
        MemberRow updated = new MemberRow(target.uuid(), target.gangId(), rank, target.name());
        city.await(player, city.database().transaction(
                connection -> city.repository().saveMember(connection, updated)), ignored -> {
            gangs.put(updated);
            announce(own.gangId(), "gang-rank", Placeholder.unparsed("player", updated.name()),
                    Placeholder.unparsed("rank", GangRules.rankName(rank)));
        });
    }

    private void money(Player player, String[] args, boolean deposit) {
        MemberRow own = require(player, deposit ? GangRules.MEMBER : GangRules.LEADER).orElse(null);
        if (own == null) {
            return;
        }
        OptionalLong amount = args.length < 2 ? OptionalLong.empty() : Money.parse(args[1]);
        Gang gang = gangs.gang(own.gangId()).orElse(null);
        if (gang == null || amount.isEmpty() || amount.getAsLong() <= 0) {
            city.send(player, "bank-invalid-amount");
            return;
        }
        AccountId personal = AccountId.player(player.getUniqueId());
        TransferRequest request = TransferRequest.of(deposit ? personal : gang.account(),
                deposit ? gang.account() : personal, amount.getAsLong(), TransactionType.GANG,
                (deposit ? "Deposito in " : "Prelievo da ") + gang.name());
        city.charge(player, request, () -> announce(gang.id(),
                deposit ? "gang-deposit" : "gang-withdraw",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("amount", Money.format(amount.getAsLong()))));
    }

    private void dissolve(Player player, String[] args) {
        MemberRow own = require(player, GangRules.LEADER).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("conferma")) {
            city.send(player, "gang-dissolve-confirm");
            return;
        }
        if (!busy.add(player.getUniqueId())) {
            return;
        }
        // Prima la cassa torna al capo, poi si cancella la gang.
        CompletableFuture<Void> dissolved = city.bank().find(gang.account()).thenCompose(account -> {
            long balance = account.map(Account::balanceCents).orElse(0L);
            if (balance <= 0) {
                return CompletableFuture.completedFuture(true);
            }
            return city.bank().transfer(TransferRequest.of(gang.account(),
                            AccountId.player(player.getUniqueId()), balance, TransactionType.GANG,
                            "Scioglimento " + gang.name()))
                    .thenApply(result -> result.successful());
        }).thenCompose(emptied -> emptied
                ? city.database().transaction(
                        connection -> city.repository().deleteGang(connection, gang.id()))
                : CompletableFuture.failedFuture(new IllegalStateException("Cassa non svuotata")));
        finish(player, dissolved, ignored -> {
            announce(gang.id(), "gang-dissolved", gangName(gang));
            gangs.removeGang(gang.id());
        });
    }

    private void setBlackMarket(Player player, String[] args) {
        if (!player.hasPermission(City.ADMIN) || args.length < 2 || !args[1].equalsIgnoreCase("imposta")) {
            city.send(player, "no-permission");
            return;
        }
        places.set(Places.BLACK_MARKET, player.getLocation());
        city.send(player, "place-saved", Placeholder.unparsed("place", "mercato nero"));
    }

    private void blackMarket(Player player, String[] args) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        if (!places.isNear(player.getLocation(), Places.BLACK_MARKET, City.REACH)) {
            city.send(player, "armory-far");
            return;
        }
        List<Weapons.Offer> offers = Weapons.offers(city, "armi.mercato-nero");
        Weapons.Offer offer = args.length < 2 ? null : Weapons.find(offers, args[1]).orElse(null);
        if (offer == null) {
            city.send(player, "armory-header");
            offers.forEach(entry -> player.sendMessage(city.messages().get("armory-line",
                    Placeholder.unparsed("command", "/gang armeria " + entry.weapon()),
                    Placeholder.unparsed("name", entry.name()),
                    Placeholder.unparsed("price", Money.format(entry.priceCents())))));
            return;
        }
        if (!Weapons.available()) {
            city.send(player, "armory-unavailable");
            return;
        }
        if (offer.priceCents() <= 0) {
            deliver(player, offer, null);
            return;
        }
        TransferRequest payment = TransferRequest.of(gang.account(), AccountId.TREASURY,
                offer.priceCents(), TransactionType.GANG, "Mercato nero: " + offer.weapon());
        city.charge(player, payment, () -> deliver(player, offer, payment));
    }

    private void deliver(Player player, Weapons.Offer offer, TransferRequest paid) {
        if (player.isOnline() && Weapons.give(city, player, offer)) {
            city.send(player, "armory-given", Placeholder.unparsed("name", offer.name()));
            return;
        }
        if (paid != null) {
            city.await(player, city.bank().transfer(TransferRequest.of(AccountId.TREASURY, paid.from(),
                    paid.amountCents(), TransactionType.GANG, "Rimborso mercato nero")), ignored -> { });
        }
        city.send(player, "armory-unavailable");
    }

    private void chat(Player player, String[] args) {
        MemberRow own = require(player, GangRules.MEMBER).orElse(null);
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
                online.sendMessage(city.messages().get("gang-chat-line",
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
}
