package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.bank.TransferResult;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.GangRow;
import it.adryh.scirocca.core.city.CityRepository.KitClaim;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.city.Items;
import it.adryh.scirocca.core.city.Weapons;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;

/**
 * Tutto ciò che cambia una gang. Ogni metodo ricontrolla gradi e condizioni al momento
 * dell'azione (il menu può essere vecchio) e tiene occupata la gang finché ha finito, così
 * due operazioni non si accavallano. Thread principale.
 */
final class GangActions {

    record Invite(String gangId, String inviter, long expiresAt) {
    }

    /** Modello dell'oggetto e dell'armatura indossata nella resource pack. */
    static final NamespacedKey VEST = new NamespacedKey("scirocca", "giubbotto");

    private final City city;
    private final GangService gangs;
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Set<String> locks = new HashSet<>();

    GangActions(City city, GangService gangs) {
        this.city = city;
        this.gangs = gangs;
    }

    void clear() {
        invites.clear();
        locks.clear();
    }

    long foundingCost() {
        return city.settings().cents("gang.costo-fondazione");
    }

    int maxMembers() {
        return city.settings().number("gang.membri-massimi");
    }

    /** La proposta di assunzione ancora valida. */
    Optional<Invite> invite(UUID uuid) {
        return Optional.ofNullable(invites.get(uuid))
                .filter(found -> found.expiresAt() >= System.currentTimeMillis()
                        && gangs.gang(found.gangId()).isPresent());
    }

    // ---- fondazione ----

    void create(Player player, String name, String tag, GangColor color, Runnable created) {
        if (!GangRules.validName(name) || !GangRules.validTag(tag)) {
            city.send(player, "gang-name-invalid");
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
        Gang gang = new Gang(UUID.randomUUID().toString(), name, tag, color);
        MemberRow leader = new MemberRow(player.getUniqueId(), gang.id(), GangRules.LEADER, player.getName());
        long cost = foundingCost();
        TransferRequest fee = cost <= 0 ? null : TransferRequest.of(AccountId.player(player.getUniqueId()),
                AccountId.TREASURY, cost, TransactionType.FEE, "Fondazione gang " + name);

        locked(player, List.of(person(player.getUniqueId()), "n:" + name.toLowerCase(Locale.ROOT), "t:" + tag),
                () -> city.bank().openAccount(gang.account(), "Gang " + name)
                        .thenCompose(account -> fee == null ? CompletableFuture.completedFuture(true)
                                : city.bank().transfer(fee).thenApply(TransferResult::successful))
                        .thenCompose(paid -> paid
                                ? register(gang, leader, fee)
                                : CompletableFuture.completedFuture(false)),
                done -> {
                    if (!done) {
                        city.send(player, "bank-insufficient");
                        return;
                    }
                    gangs.put(gang);
                    gangs.put(leader);
                    invites.remove(player.getUniqueId());
                    city.send(player, "gang-created", gangName(gang));
                    seedTreasury(gang);
                    created.run();
                });
    }

    /** Registra la gang; se la scrittura fallisce la quota torna al fondatore. */
    private CompletableFuture<Boolean> register(Gang gang, MemberRow leader, TransferRequest fee) {
        return city.database().transaction(connection -> {
            city.repository().createGang(connection,
                    new GangRow(gang.id(), gang.name(), gang.tag()), leader);
            return city.repository().saveGangColor(connection, gang.id(), gang.color().hex());
        }).handle((ignored, error) -> error).thenCompose(error -> {
            if (error == null) {
                return CompletableFuture.completedFuture(true);
            }
            CompletableFuture<?> refund = fee == null ? CompletableFuture.completedFuture(null)
                    : city.bank().transfer(TransferRequest.of(AccountId.TREASURY, fee.from(),
                            fee.amountCents(), TransactionType.FEE, "Rimborso gang"));
            return refund.thenCompose(done -> CompletableFuture.<Boolean>failedFuture(error));
        });
    }

    /** La cassa iniziale compresa nel pacchetto di partenza. */
    private void seedTreasury(Gang gang) {
        long seed = city.settings().cents("gang.kit.cassa-iniziale");
        if (seed > 0) {
            city.await(null, city.bank().transfer(TransferRequest.of(AccountId.TREASURY, gang.account(),
                    seed, TransactionType.GANG, "Cassa iniziale")), ignored -> { });
        }
    }

    // ---- assunzioni, uscite e gradi ----

    void hire(Player player, UUID targetId, Runnable then) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !player.canSee(target)) {
            city.send(player, "player-offline");
        } else if (gangs.member(targetId).isPresent()) {
            city.send(player, "gang-target-busy");
        } else if (gangs.membersOf(gang.id()).size() >= maxMembers()) {
            city.send(player, "gang-full");
        } else if (invite(targetId).filter(other -> !other.gangId().equals(gang.id())).isPresent()) {
            city.send(player, "gang-target-pending");
        } else {
            long seconds = Math.max(30, city.settings().number("gang.invito-secondi"));
            invites.put(targetId, new Invite(gang.id(), player.getName(),
                    System.currentTimeMillis() + seconds * 1000));
            city.send(target, "gang-offer", gangName(gang), Placeholder.unparsed("player", player.getName()));
            city.send(player, "gang-invite-sent", Placeholder.unparsed("player", target.getName()));
        }
        then.run();
    }

    void accept(Player player, Runnable joined) {
        Invite invite = invite(player.getUniqueId()).orElse(null);
        Gang gang = invite == null ? null : gangs.gang(invite.gangId()).orElse(null);
        if (gang == null || gangs.member(player.getUniqueId()).isPresent()) {
            city.send(player, "gang-invite-none");
            return;
        }
        if (gangs.membersOf(gang.id()).size() >= maxMembers()) {
            city.send(player, "gang-full");
            return;
        }
        MemberRow row = new MemberRow(player.getUniqueId(), gang.id(), GangRules.MEMBER, player.getName());
        locked(player, List.of(person(player.getUniqueId()), group(gang.id())),
                () -> city.database().transaction(
                        connection -> city.repository().saveMember(connection, row)),
                ignored -> {
                    invites.remove(player.getUniqueId());
                    gangs.put(row);
                    announce(gang.id(), "gang-joined", Placeholder.unparsed("player", player.getName()));
                    joined.run();
                });
    }

    void decline(Player player) {
        Invite invite = invites.remove(player.getUniqueId());
        if (invite == null) {
            city.send(player, "gang-invite-none");
            return;
        }
        city.send(player, "gang-declined");
        Player inviter = Bukkit.getPlayerExact(invite.inviter());
        if (inviter != null) {
            city.send(inviter, "gang-invite-refused", Placeholder.unparsed("player", player.getName()));
        }
    }

    void leave(Player player, Runnable left) {
        MemberRow own = require(player, GangRules.MEMBER).orElse(null);
        if (own == null) {
            return;
        }
        if (GangRules.isBoss(own.rank())) {
            city.send(player, "gang-boss-leave");
            return;
        }
        remove(player, own, () -> {
            city.send(player, "gang-left");
            announce(own.gangId(), "gang-member-left", Placeholder.unparsed("player", own.name()));
            left.run();
        });
    }

    void fire(Player player, UUID targetId, Runnable then) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        MemberRow target = own == null ? null : colleague(player, own, targetId).orElse(null);
        if (target == null) {
            return;
        }
        if (!GangRules.canKick(own.rank(), target.rank())) {
            city.send(player, "no-permission");
            return;
        }
        remove(player, target, () -> {
            announce(own.gangId(), "gang-kicked", Placeholder.unparsed("player", target.name()));
            Player online = Bukkit.getPlayer(target.uuid());
            if (online != null) {
                city.send(online, "gang-fired");
            }
            then.run();
        });
    }

    private void remove(Player author, MemberRow target, Runnable then) {
        locked(author, List.of(person(target.uuid()), group(target.gangId())),
                () -> city.database().transaction(
                        connection -> city.repository().deleteMember(connection, target.uuid())),
                ignored -> {
                    gangs.removeMember(target.uuid());
                    then.run();
                });
    }

    void setRank(Player player, UUID targetId, int rank, Runnable then) {
        MemberRow own = require(player, GangRules.LEADER).orElse(null);
        MemberRow target = own == null ? null : colleague(player, own, targetId).orElse(null);
        if (target == null || GangRules.isBoss(target.rank()) || GangRules.isBoss(rank)) {
            return;
        }
        MemberRow updated = new MemberRow(target.uuid(), target.gangId(), rank, target.name());
        locked(player, List.of(person(target.uuid()), group(own.gangId())),
                () -> city.database().transaction(
                        connection -> city.repository().saveMember(connection, updated)),
                ignored -> {
                    gangs.put(updated);
                    announceRank(updated);
                    then.run();
                });
    }

    /** Il capo cede il comando e diventa vice. */
    void handOver(Player player, UUID targetId, Runnable then) {
        MemberRow own = require(player, GangRules.LEADER).orElse(null);
        MemberRow target = own == null ? null : colleague(player, own, targetId).orElse(null);
        if (target == null || target.uuid().equals(own.uuid())) {
            return;
        }
        MemberRow boss = new MemberRow(target.uuid(), target.gangId(), GangRules.LEADER, target.name());
        MemberRow former = new MemberRow(own.uuid(), own.gangId(), GangRules.DEPUTY, own.name());
        locked(player, List.of(person(own.uuid()), person(target.uuid()), group(own.gangId())),
                () -> city.database().transaction(connection -> {
                    city.repository().saveMember(connection, former);
                    return city.repository().saveMember(connection, boss);
                }),
                ignored -> {
                    gangs.put(former);
                    gangs.put(boss);
                    announceRank(boss);
                    announceRank(former);
                    then.run();
                });
    }

    // ---- cassa ----

    void money(Player player, long cents, boolean deposit, Runnable then) {
        MemberRow own = require(player, deposit ? GangRules.MEMBER : GangRules.LEADER).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        if (cents <= 0) {
            city.send(player, "bank-invalid-amount");
            return;
        }
        AccountId personal = AccountId.player(player.getUniqueId());
        TransferRequest request = TransferRequest.of(deposit ? personal : gang.account(),
                deposit ? gang.account() : personal, cents, TransactionType.GANG,
                (deposit ? "Deposito di " : "Prelievo di ") + player.getName());
        locked(player, List.of(group(gang.id())), () -> city.bank().transfer(request), result -> {
            if (result.successful()) {
                announce(gang.id(), deposit ? "gang-deposit" : "gang-withdraw",
                        Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("amount", Money.format(cents)));
            } else {
                reportFailure(player, result, deposit ? "bank-insufficient" : "gang-treasury-empty");
            }
            then.run();
        });
    }

    void dissolve(Player player, Runnable then) {
        MemberRow own = require(player, GangRules.LEADER).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        // Prima la cassa torna al capo, poi si cancella la gang.
        locked(player, List.of(person(player.getUniqueId()), group(gang.id())),
                () -> city.bank().find(gang.account()).thenCompose(account -> {
                    long balance = account.map(found -> found.balanceCents()).orElse(0L);
                    if (balance <= 0) {
                        return CompletableFuture.completedFuture(true);
                    }
                    return city.bank().transfer(TransferRequest.of(gang.account(),
                                    AccountId.player(player.getUniqueId()), balance, TransactionType.GANG,
                                    "Scioglimento " + gang.name()))
                            .thenApply(TransferResult::successful);
                }).thenCompose(emptied -> emptied
                        ? city.database().transaction(
                                connection -> city.repository().deleteGang(connection, gang.id()))
                        : CompletableFuture.<Void>failedFuture(
                                new IllegalStateException("Cassa non svuotata"))),
                ignored -> {
                    announce(gang.id(), "gang-dissolved", gangName(gang));
                    gangs.removeGang(gang.id());
                    invites.values().removeIf(invite -> invite.gangId().equals(gang.id()));
                    then.run();
                });
    }

    // ---- armeria ----

    void buy(Player player, Weapons.Offer offer, Runnable then) {
        MemberRow own = require(player, GangRules.DEPUTY).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        if (!Weapons.available() || !Weapons.installed(offer.weapon())) {
            city.send(player, "armory-unavailable");
            return;
        }
        if (freeSlots(player) < 1) {
            city.send(player, "inventory-full");
            return;
        }
        if (offer.priceCents() <= 0) {
            deliver(player, offer, null);
            then.run();
            return;
        }
        TransferRequest payment = TransferRequest.of(gang.account(), AccountId.TREASURY,
                offer.priceCents(), TransactionType.GANG, "Armeria: " + offer.name());
        locked(player, List.of(group(gang.id())), () -> city.bank().transfer(payment), result -> {
            if (result.successful()) {
                deliver(player, offer, payment);
            } else {
                reportFailure(player, result, "gang-treasury-empty");
            }
            then.run();
        });
    }

    private void deliver(Player player, Weapons.Offer offer, TransferRequest paid) {
        if (player.isOnline() && Weapons.give(city, player, offer)) {
            city.send(player, "armory-given", Placeholder.unparsed("name", offer.name()));
            return;
        }
        if (paid != null) {
            city.await(player, city.bank().transfer(TransferRequest.of(AccountId.TREASURY, paid.from(),
                    paid.amountCents(), TransactionType.GANG, "Rimborso armeria")), ignored -> { });
        }
        city.send(player, "armory-unavailable");
    }

    // ---- pacchetto di partenza ----

    void claimKit(Player player, Runnable then) {
        MemberRow own = require(player, GangRules.MEMBER).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        boolean leader = GangRules.isBoss(own.rank());
        // Il controllo sullo spazio usa il pacchetto più grande che potrebbe arrivare.
        List<StarterKit> possible = new ArrayList<>();
        possible.add(StarterKit.load(city.settings(), false));
        if (leader) {
            possible.add(StarterKit.load(city.settings(), true));
        }
        // Senza le armi installate il ritiro non parte: non si consuma niente a vuoto.
        List<String> missing = Weapons.missing(possible.stream()
                .flatMap(kit -> kit.weapons().stream()).distinct().toList());
        if (!Weapons.available() || !missing.isEmpty()) {
            city.send(player, "gang-kit-unavailable");
            if (player.hasPermission(City.ADMIN)) {
                if (Weapons.available()) {
                    city.send(player, "weapons-missing-files",
                            Placeholder.unparsed("weapons", String.join(", ", missing)));
                } else {
                    city.send(player, "weapons-missing-plugin");
                }
            }
            return;
        }
        if (freeSlots(player) < possible.stream().mapToInt(StarterKit::slots).max().orElse(0)) {
            city.send(player, "inventory-full");
            return;
        }
        int limit = city.settings().number("gang.kit.membri");
        locked(player, List.of(person(player.getUniqueId()), group(gang.id())),
                () -> city.database().transaction(connection -> city.repository().claimKit(
                        connection, gang.id(), player.getUniqueId(), leader, limit,
                        System.currentTimeMillis())),
                claim -> {
                    if (claim == KitClaim.ALREADY) {
                        city.send(player, "gang-kit-already");
                    } else if (claim == KitClaim.EMPTY) {
                        city.send(player, "gang-kit-empty");
                    } else {
                        handOut(player, gang, claim == KitClaim.BOSS);
                    }
                    then.run();
                });
    }

    private void handOut(Player player, Gang gang, boolean boss) {
        StarterKit kit = StarterKit.load(city.settings(), boss);
        int delivered = 0;
        if (player.isOnline()) {
            for (String weapon : kit.weapons()) {
                if (Weapons.give(city, player, new Weapons.Offer(weapon, weapon, 0, 0))) {
                    delivered++;
                }
            }
        }
        if (!player.isOnline() || (delivered == 0 && !kit.weapons().isEmpty())) {
            city.await(player, city.database().transaction(connection -> city.repository().releaseKit(
                    connection, gang.id(), player.getUniqueId())), ignored -> { });
            city.send(player, "gang-kit-unavailable");
            return;
        }
        Items.give(player, vest(gang));
        if (kit.food() > 0) {
            Items.give(player, new ItemStack(Material.COOKED_BEEF, kit.food()));
        }
        city.send(player, "gang-kit-claimed", gangName(gang));
    }

    /**
     * Il giubbotto antiproiettile: uguale per tutte le gang, con l'aspetto della resource pack.
     * Protegge come il corpetto di cuoio su cui si basa.
     */
    ItemStack vest(Gang gang) {
        ItemStack item = new ItemStack(Material.LEATHER_CHESTPLATE);
        ItemMeta meta = item.getItemMeta();
        if (city.theme().iconsEnabled()) {
            meta.setItemModel(VEST);
            EquippableComponent worn = meta.getEquippable();
            worn.setSlot(EquipmentSlot.CHEST);
            worn.setModel(VEST);
            meta.setEquippable(worn);
        }
        meta.displayName(city.messages().get("gang-vest-item", gangName(gang))
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    // ---- di servizio ----

    /** La gang del giocatore, con il grado richiesto; avvisa se manca qualcosa. */
    Optional<MemberRow> require(Player player, int minimumRank) {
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

    private Optional<MemberRow> colleague(Player player, MemberRow own, UUID targetId) {
        Optional<MemberRow> target = gangs.member(targetId)
                .filter(row -> row.gangId().equals(own.gangId()));
        if (target.isEmpty()) {
            city.send(player, "gang-member-unknown");
        }
        return target;
    }

    void announce(String gangId, String key, TagResolver... placeholders) {
        gangs.membersOf(gangId).forEach(row -> {
            Player online = Bukkit.getPlayer(row.uuid());
            if (online != null) {
                city.send(online, key, placeholders);
            }
        });
    }

    private void announceRank(MemberRow row) {
        announce(row.gangId(), "gang-rank", Placeholder.unparsed("player", row.name()),
                Placeholder.unparsed("rank", GangRules.rankName(row.rank())));
    }

    private void reportFailure(Player player, TransferResult result, String insufficientKey) {
        city.send(player, result.status() == TransferResult.Status.INSUFFICIENT_FUNDS
                ? insufficientKey : "city-error");
    }

    static TagResolver gangName(Gang gang) {
        return Placeholder.unparsed("gang", gang.name());
    }

    private static int freeSlots(Player player) {
        int free = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType() == Material.AIR) {
                free++;
            }
        }
        return free;
    }

    private static String person(UUID uuid) {
        return "p:" + uuid;
    }

    private static String group(String gangId) {
        return "g:" + gangId;
    }

    /** Esegue il lavoro solo se nessuna delle chiavi è occupata, e le libera alla fine. */
    private <T> void locked(Player player, List<String> keys, Supplier<CompletableFuture<T>> work,
                            Consumer<T> then) {
        if (keys.stream().anyMatch(locks::contains)) {
            city.send(player, "gang-busy");
            return;
        }
        locks.addAll(keys);
        work.get().whenCompleteAsync((value, error) -> {
            // Sblocco e aggiornamento in memoria avvengono nello stesso passaggio.
            keys.forEach(locks::remove);
            if (error != null) {
                city.plugin().getLogger().log(Level.SEVERE, "Operazione sulla gang fallita", error);
                city.send(player, "city-error");
                return;
            }
            then.accept(value);
        }, city.mainThread());
    }
}
