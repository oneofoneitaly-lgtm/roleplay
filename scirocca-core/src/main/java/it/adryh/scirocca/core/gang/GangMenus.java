package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.Account;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.Transaction;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository.KitState;
import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import it.adryh.scirocca.core.city.Weapons;
import it.adryh.scirocca.core.gui.Dialogs;
import it.adryh.scirocca.core.gui.Menu;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

/** I menu del contatto delle gang. Ognuno rilegge lo stato quando viene aperto. */
final class GangMenus {

    /** Oggetto invisibile della resource pack: copre i riquadri disegnati nello sfondo. */
    private static final NamespacedKey INVISIBLE = new NamespacedKey("scirocca", "vuoto");
    private static final DateTimeFormatter HISTORY_TIME =
            DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ITALY);
    private static final int HISTORY_LINES = 8;
    /** I tre pulsanti rapidi della cassa, scritti anche nello sfondo: 100, 500 e 1000 euro. */
    private static final List<Long> QUICK_CENTS = List.of(10_000L, 50_000L, 100_000L);

    private final City city;
    private final GangService gangs;
    private final GangActions actions;
    private final GangNpc npc;

    GangMenus(City city, GangService gangs, GangActions actions, GangNpc npc) {
        this.city = city;
        this.gangs = gangs;
        this.actions = actions;
        this.npc = npc;
    }

    /** Il primo menu: dipende dal fatto di avere già una gang. */
    void open(Player player) {
        if (gangs.member(player.getUniqueId()).isPresent()) {
            main(player);
        } else {
            visitor(player);
        }
    }

    // ---- chi non ha una gang ----

    private void visitor(Player player) {
        GangActions.Invite invite = actions.invite(player.getUniqueId()).orElse(null);
        Gang offering = invite == null ? null : gangs.gang(invite.gangId()).orElse(null);
        Menu menu = menu(offering == null ? "fonda" : "fonda_invito", text("gui-gang-contact"));

        tile(menu, GangLayout.FOUND, Material.NETHER_STAR, "gui-found", "gui-found-lore",
                this::askName, price());
        menu.item(31, item(Material.GOLD_INGOT, text("gui-found-price", price()),
                lines("gui-found-price-lore", Placeholder.unparsed("seed",
                        Money.format(city.settings().cents("clan.kit.cassa-iniziale"))))));
        tile(menu, GangLayout.VISITOR_RANKING, Material.BOOK, "gui-ranking", "gui-ranking-lore",
                viewer -> ranking(viewer, 0));
        if (offering != null) {
            TagResolver values = TagResolver.resolver(GangActions.gangName(offering),
                    Placeholder.unparsed("player", invite.inviter()));
            tile(menu, GangLayout.ACCEPT, Material.LIME_CONCRETE, "gui-accept", "gui-offer-lore",
                    viewer -> actions.accept(viewer, () -> reopen(viewer, this::main)), values);
            tile(menu, GangLayout.DECLINE, Material.RED_CONCRETE, "gui-decline", "gui-offer-lore",
                    viewer -> {
                        actions.decline(viewer);
                        visitor(viewer);
                    }, values);
        }
        menu.open(player);
    }

    private void askName(Player player) {
        askName(player, "", "", text("gui-name-body", price()));
    }

    private void askName(Player player, String name, String tag, Component body) {
        player.closeInventory();
        Dialogs.ask(player, city.mainThread(), text("gui-name-title"), body,
                List.of(new Dialogs.Field("nome", text("gui-name-field"), 16, name),
                        new Dialogs.Field("sigla", text("gui-tag-field"), 5, tag)),
                text("gui-next"), text("gui-cancel"),
                guarded((viewer, values) -> {
                    String chosen = values.get(0);
                    String initials = values.get(1).toUpperCase(Locale.ROOT);
                    if (!GangRules.validName(chosen) || !GangRules.validTag(initials)) {
                        askName(viewer, chosen, initials, text("gang-name-invalid"));
                    } else if (gangs.taken(chosen, initials)) {
                        askName(viewer, chosen, initials, text("gang-taken"));
                    } else {
                        colors(viewer, chosen, initials);
                    }
                }));
    }

    private void colors(Player player, String name, String tag) {
        Menu menu = menu("elenco", text("gui-color-title"));
        int[] slots = {19, 21, 23, 25, 28, 30, 32, 34};
        GangColor[] colors = GangColor.values();
        for (int i = 0; i < colors.length; i++) {
            GangColor color = colors[i];
            button(menu, slots[i], item(swatch(color), Component.text(color.label(), TextColor.color(color.rgb())),
                    lines("gui-color-lore")), viewer -> confirmFounding(viewer, name, tag, color));
        }
        back(menu, this::visitor);
        menu.open(player);
    }

    private void confirmFounding(Player player, String name, String tag, GangColor color) {
        TagResolver values = TagResolver.resolver(
                Placeholder.unparsed("gang", name), Placeholder.unparsed("tag", tag),
                Placeholder.unparsed("color", color.label()), price());
        confirm(player, text("gui-confirm-found-title"),
                item(swatch(color), text("gui-confirm-found", values),
                        lines("gui-confirm-found-lore", values)),
                viewer -> {
                    viewer.closeInventory();
                    actions.create(viewer, name, tag, color, () -> reopen(viewer, this::kit));
                },
                this::visitor);
    }

    // ---- menu principale ----

    private void main(Player player) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            visitor(player);
            return;
        }
        withTreasury(player, gang, balance -> {
            MemberRow current = gangs.member(player.getUniqueId()).orElse(null);
            if (current == null || !current.gangId().equals(gang.id())) {
                visitor(player);
                return;
            }
            boolean boss = GangRules.isBoss(current.rank());
            boolean manager = GangRules.canManage(current.rank());
            Menu menu = menu(boss ? "principale_capo" : "principale",
                    Component.text(gang.name(), titleColor(gang.color())));
            TagResolver values = TagResolver.resolver(GangActions.gangName(gang),
                    Placeholder.unparsed("tag", gang.tag()),
                    Placeholder.unparsed("rank", GangRules.rankName(current.rank())),
                    Placeholder.unparsed("amount", Integer.toString(gangs.membersOf(gang.id()).size())),
                    Placeholder.unparsed("max", Integer.toString(actions.maxMembers())),
                    Placeholder.unparsed("balance", Money.format(balance)));
            menu.item(GangLayout.HEADER_SLOT, item(swatch(gang.color()),
                    text("gui-gang-card", values), lines("gui-gang-card-lore", values)));

            tile(menu, GangLayout.MEMBERS, Material.PLAYER_HEAD, "gui-members", "gui-members-lore",
                    viewer -> members(viewer, 0), values);
            tile(menu, GangLayout.HIRE, Material.WRITABLE_BOOK, "gui-hire",
                    manager ? "gui-hire-lore" : "gui-locked-deputy",
                    manager ? viewer -> hire(viewer, 0) : null, values);
            tile(menu, GangLayout.TREASURY, Material.GOLD_BLOCK, "gui-treasury", "gui-treasury-lore",
                    this::treasury, values);
            tile(menu, GangLayout.ARMORY, Material.CROSSBOW, "gui-armory",
                    manager ? "gui-armory-lore" : "gui-locked-deputy",
                    manager ? viewer -> armory(viewer, 0) : null, values);
            tile(menu, GangLayout.KIT, Material.CHEST, "gui-kit", "gui-kit-lore", this::kit, values);
            tile(menu, GangLayout.RANKING, Material.BOOK, "gui-ranking", "gui-ranking-lore",
                    viewer -> ranking(viewer, 0), values);
            if (boss) {
                tile(menu, GangLayout.QUIT, Material.TNT, "gui-dissolve", "gui-dissolve-lore",
                        viewer -> confirm(viewer, text("gui-confirm-dissolve-title"),
                                item(Material.TNT, text("gui-dissolve", values),
                                        lines("gui-dissolve-lore", values)),
                                chief -> {
                                    chief.closeInventory();
                                    actions.dissolve(chief, () -> { });
                                }, this::main), values);
            } else {
                tile(menu, GangLayout.QUIT, Material.OAK_DOOR, "gui-leave", "gui-leave-lore",
                        viewer -> confirm(viewer, text("gui-confirm-leave-title"),
                                item(Material.OAK_DOOR, text("gui-leave", values),
                                        lines("gui-leave-lore", values)),
                                member -> {
                                    member.closeInventory();
                                    actions.leave(member, () -> { });
                                }, this::main), values);
            }
            menu.open(player);
        });
    }

    // ---- membri e assunzioni ----

    private void members(Player player, int page) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        if (own == null) {
            visitor(player);
            return;
        }
        List<MemberRow> rows = gangs.membersOf(own.gangId());
        Menu menu = menu("elenco", text("gui-members-title",
                Placeholder.unparsed("amount", Integer.toString(rows.size())),
                Placeholder.unparsed("max", Integer.toString(actions.maxMembers()))));
        paginate(menu, rows, page, this::members, (slot, row) -> {
            boolean manageable = !row.uuid().equals(own.uuid())
                    && GangRules.canKick(own.rank(), row.rank());
            boolean online = Bukkit.getPlayer(row.uuid()) != null;
            TagResolver values = TagResolver.resolver(
                    Placeholder.unparsed("player", row.name()),
                    Placeholder.unparsed("rank", GangRules.rankName(row.rank())),
                    Placeholder.component("status", text(online ? "gui-online" : "gui-offline")));
            ItemStack head = head(row.uuid(), text("gui-member-name", values),
                    lines(manageable ? "gui-member-lore-manage" : "gui-member-lore", values));
            if (manageable) {
                button(menu, slot, head, viewer -> member(viewer, row.uuid()));
            } else {
                menu.item(slot, head);
            }
        });
        back(menu, this::main);
        menu.open(player);
    }

    private void member(Player player, UUID targetId) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        MemberRow target = gangs.member(targetId).orElse(null);
        if (own == null || target == null || !own.gangId().equals(target.gangId())) {
            open(player);
            return;
        }
        boolean boss = GangRules.isBoss(own.rank()) && !GangRules.isBoss(target.rank());
        boolean fireable = GangRules.canKick(own.rank(), target.rank());
        TagResolver values = TagResolver.resolver(
                Placeholder.unparsed("player", target.name()),
                Placeholder.unparsed("rank", GangRules.rankName(target.rank())),
                Placeholder.component("status", text(
                        Bukkit.getPlayer(targetId) != null ? "gui-online" : "gui-offline")));
        Menu menu = menu("membro", Component.text(target.name(), NamedTextColor.WHITE));
        menu.item(GangLayout.SUBJECT_SLOT, head(targetId, text("gui-member-name", values),
                lines("gui-member-lore", values)));
        Consumer<Player> refresh = viewer -> reopen(viewer, who -> member(who, targetId));

        boolean promotable = boss && target.rank() == GangRules.MEMBER;
        tile(menu, GangLayout.PROMOTE, Material.LIME_DYE, "gui-promote",
                promotable ? "gui-promote-lore" : "gui-unavailable",
                promotable ? viewer -> actions.setRank(viewer, targetId, GangRules.DEPUTY,
                        () -> refresh.accept(viewer)) : null, values);
        boolean demotable = boss && target.rank() == GangRules.DEPUTY;
        tile(menu, GangLayout.DEMOTE, Material.ORANGE_DYE, "gui-demote",
                demotable ? "gui-demote-lore" : "gui-unavailable",
                demotable ? viewer -> actions.setRank(viewer, targetId, GangRules.MEMBER,
                        () -> refresh.accept(viewer)) : null, values);
        tile(menu, GangLayout.FIRE, Material.RED_DYE, "gui-fire",
                fireable ? "gui-fire-lore" : "gui-unavailable",
                fireable ? viewer -> confirm(viewer, text("gui-confirm-fire-title"),
                        head(targetId, text("gui-fire", values), lines("gui-fire-lore", values)),
                        chief -> actions.fire(chief, targetId,
                                () -> reopen(chief, who -> members(who, 0))),
                        who -> member(who, targetId)) : null, values);
        tile(menu, GangLayout.HAND_OVER, Material.GOLDEN_HELMET, "gui-hand-over",
                boss ? "gui-hand-over-lore" : "gui-unavailable",
                boss ? viewer -> confirm(viewer, text("gui-confirm-hand-over-title"),
                        head(targetId, text("gui-hand-over", values), lines("gui-hand-over-lore", values)),
                        chief -> actions.handOver(chief, targetId, () -> reopen(chief, this::main)),
                        who -> member(who, targetId)) : null, values);
        back(menu, viewer -> members(viewer, 0));
        menu.open(player);
    }

    private void hire(Player player, int page) {
        if (actions.require(player, GangRules.DEPUTY).isEmpty()) {
            return;
        }
        List<Player> candidates = new ArrayList<>(Bukkit.getOnlinePlayers().stream()
                .filter(other -> !other.equals(player) && player.canSee(other)
                        && gangs.member(other.getUniqueId()).isEmpty())
                .toList());
        candidates.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        Menu menu = menu("elenco", text("gui-hire-title"));
        paginate(menu, candidates, page, this::hire, (slot, candidate) -> {
            TagResolver name = Placeholder.unparsed("player", candidate.getName());
            UUID targetId = candidate.getUniqueId();
            button(menu, slot, head(targetId, text("gui-candidate-name", name),
                            lines("gui-candidate-lore", name)),
                    viewer -> actions.hire(viewer, targetId, () -> hire(viewer, page)));
        });
        if (candidates.isEmpty()) {
            menu.item(22, item(Material.BARRIER, text("gui-hire-empty"), lines("gui-hire-empty-lore")));
        }
        back(menu, this::main);
        menu.open(player);
    }

    // ---- cassa ----

    private void treasury(Player player) {
        Gang gang = gangs.gangOf(player.getUniqueId()).orElse(null);
        if (gang == null) {
            visitor(player);
            return;
        }
        city.await(player, city.bank().find(gang.account()).thenCompose(account ->
                city.bank().history(gang.account(), HISTORY_LINES).thenApply(history ->
                        new Ledger(account.map(Account::balanceCents).orElse(0L), history))),
                ledger -> {
                    MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
                    if (own == null || !own.gangId().equals(gang.id()) || !npc.isNear(player)) {
                        return;
                    }
                    boolean boss = GangRules.isBoss(own.rank());
                    Menu menu = menu("cassa", text("gui-treasury-title"));
                    TagResolver balance = Placeholder.unparsed("balance", Money.format(ledger.balance()));
                    menu.item(GangLayout.HEADER_SLOT, item(Material.GOLD_BLOCK,
                            text("gui-balance", balance), lines("gui-balance-lore", balance)));

                    GangLayout.Tile[] deposits = {GangLayout.DEPOSIT_SMALL, GangLayout.DEPOSIT_MEDIUM,
                            GangLayout.DEPOSIT_LARGE};
                    GangLayout.Tile[] withdrawals = {GangLayout.WITHDRAW_SMALL, GangLayout.WITHDRAW_MEDIUM,
                            GangLayout.WITHDRAW_LARGE};
                    for (int i = 0; i < deposits.length; i++) {
                        long cents = QUICK_CENTS.get(i);
                        TagResolver amount = Placeholder.unparsed("amount", Money.format(cents));
                        tile(menu, deposits[i], Material.EMERALD, "gui-deposit", "gui-deposit-lore",
                                viewer -> move(viewer, cents, true), amount);
                        tile(menu, withdrawals[i], Material.REDSTONE, "gui-withdraw",
                                boss ? "gui-withdraw-lore" : "gui-locked-leader",
                                boss ? viewer -> move(viewer, cents, false) : null, amount);
                    }
                    TagResolver other = Placeholder.component("amount", text("gui-other-amount"));
                    tile(menu, GangLayout.DEPOSIT_OTHER, Material.EMERALD_BLOCK, "gui-deposit",
                            "gui-deposit-lore", viewer -> askAmount(viewer, true), other);
                    tile(menu, GangLayout.WITHDRAW_OTHER, Material.REDSTONE_BLOCK, "gui-withdraw",
                            boss ? "gui-withdraw-lore" : "gui-locked-leader",
                            boss ? viewer -> askAmount(viewer, false) : null, other);
                    menu.item(49, item(Material.BOOK, text("gui-history"), history(gang, ledger.history())));
                    back(menu, this::main);
                    menu.open(player);
                });
    }

    private record Ledger(long balance, List<Transaction> history) {
    }

    private List<Component> history(Gang gang, List<Transaction> transactions) {
        if (transactions.isEmpty()) {
            return lines("gui-history-empty");
        }
        return transactions.stream().map(transaction -> {
            boolean incoming = transaction.to().equals(gang.account());
            return text(incoming ? "gui-history-in" : "gui-history-out",
                    Placeholder.unparsed("time", HISTORY_TIME.format(
                            transaction.createdAt().atZone(ZoneId.systemDefault()))),
                    Placeholder.unparsed("amount", Money.format(transaction.amountCents())),
                    Placeholder.unparsed("reason", transaction.reason()));
        }).toList();
    }

    private void move(Player player, long cents, boolean deposit) {
        actions.money(player, cents, deposit, () -> reopen(player, this::treasury));
    }

    private void askAmount(Player player, boolean deposit) {
        player.closeInventory();
        Dialogs.ask(player, city.mainThread(),
                text(deposit ? "gui-amount-deposit-title" : "gui-amount-withdraw-title"),
                text("gui-amount-body"),
                List.of(new Dialogs.Field("importo", text("gui-amount-field"), 12, "")),
                text("gui-confirm"), text("gui-cancel"),
                guarded((viewer, values) -> {
                    OptionalLong amount = Money.parse(values.get(0));
                    if (amount.isEmpty() || amount.getAsLong() <= 0) {
                        city.send(viewer, "bank-invalid-amount");
                        return;
                    }
                    move(viewer, amount.getAsLong(), deposit);
                }));
    }

    // ---- armeria e pacchetto di partenza ----

    private void armory(Player player, int page) {
        MemberRow own = actions.require(player, GangRules.DEPUTY).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            return;
        }
        withTreasury(player, gang, balance -> {
            List<ClanGear> offers = ClanGear.load(city);
            Menu menu = menu("elenco", text("gui-armory-title",
                    Placeholder.unparsed("balance", Money.format(balance))));
            paginate(menu, offers, page, this::armory, (slot, gear) -> {
                TagResolver values = TagResolver.resolver(
                        Placeholder.unparsed("name", gear.name()),
                        Placeholder.unparsed("price", Money.format(gear.priceCents())));
                ItemStack icon = item(gear.item(), text("gui-weapon-name", values), lines("gui-weapon-lore", values));
                icon.setAmount(gear.amount());
                button(menu, slot, icon, viewer -> confirm(viewer, text("gui-confirm-buy-title"),
                        icon.clone(),
                        buyer -> actions.buy(buyer, gear, () -> reopen(buyer, who -> armory(who, page))),
                        who -> armory(who, page)));
            });
            if (offers.isEmpty()) {
                menu.item(22, item(Material.BARRIER, text("gui-armory-empty"),
                        lines("gui-armory-empty-lore")));
            }
            back(menu, this::main);
            menu.open(player);
        });
    }

    private void kit(Player player) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        Gang gang = own == null ? null : gangs.gang(own.gangId()).orElse(null);
        if (gang == null) {
            visitor(player);
            return;
        }
        city.await(player, city.database().query(connection -> city.repository().kitState(
                connection, gang.id(), player.getUniqueId())), state -> showKit(player, gang, state));
    }

    private void showKit(Player player, Gang gang, KitState state) {
        MemberRow own = gangs.member(player.getUniqueId()).orElse(null);
        if (own == null || !own.gangId().equals(gang.id()) || !npc.isNear(player)) {
            return;
        }
        boolean boss = GangRules.isBoss(own.rank()) && !state.bossTaken();
        int remaining = Math.max(0, city.settings().number("clan.kit.membri") - state.memberKits());
        StarterKit kit = StarterKit.load(city.settings(), boss);
        Menu menu = menu("kit", text(boss ? "gui-kit-boss-title" : "gui-kit-title"));

        List<ItemStack> contents = new ArrayList<>();
        for (ItemStack content : kit.items()) {
            ItemStack shown = content.clone();
            ItemMeta meta = shown.getItemMeta();
            describe(meta, text("gui-kit-item-name", Placeholder.unparsed("name", kitName(shown.getType()))),
                    lines("gui-kit-item"));
            shown.setItemMeta(meta);
            contents.add(shown);
        }
        // Prima riga: spade e scudi; seconda: armatura e provviste. Ognuna centrata.
        int split = Math.min(9, kit.swords() + kit.shields());
        placeCentered(menu, 9, contents.subList(0, Math.min(split, contents.size())));
        placeCentered(menu, 18, contents.subList(Math.min(split, contents.size()),
                Math.min(contents.size(), split + 9)));

        TagResolver values = Placeholder.unparsed("amount", Integer.toString(remaining));
        boolean available = !state.claimed() && (boss || remaining > 0);
        String lore = state.claimed() ? "gui-claim-already"
                : !available ? "gui-claim-empty"
                : boss ? "gui-claim-boss-lore" : "gui-claim-lore";
        tile(menu, GangLayout.CLAIM, Material.CHEST, "gui-claim", lore,
                available ? viewer -> actions.claimKit(viewer, () -> reopen(viewer, this::kit)) : null,
                values);
        back(menu, this::main);
        menu.open(player);
    }

    private static String kitName(Material material) {
        return switch (material) {
            case IRON_SWORD -> "Spada di ferro";
            case SHIELD -> "Scudo";
            case IRON_HELMET -> "Elmo di ferro";
            case IRON_CHESTPLATE -> "Corazza di ferro";
            case IRON_LEGGINGS -> "Gambali di ferro";
            case IRON_BOOTS -> "Schinieri di ferro";
            case COOKED_BEEF -> "Provviste";
            default -> material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    private static void placeCentered(Menu menu, int firstSlot, List<ItemStack> items) {
        int shown = Math.min(9, items.size());
        for (int i = 0; i < shown; i++) {
            menu.item(firstSlot + (9 - shown) / 2 + i, items.get(i));
        }
    }

    // ---- classifica e conferme ----

    private void ranking(Player player, int page) {
        List<Gang> sorted = new ArrayList<>(gangs.all());
        sorted.sort(Comparator.<Gang>comparingInt(gang -> gangs.membersOf(gang.id()).size()).reversed()
                .thenComparing(Gang::name, String.CASE_INSENSITIVE_ORDER));
        Menu menu = menu("elenco", text("gui-ranking-title"));
        paginate(menu, sorted, page, this::ranking, (slot, gang) -> {
            TagResolver values = TagResolver.resolver(GangActions.gangName(gang),
                    Placeholder.unparsed("tag", gang.tag()),
                    Placeholder.unparsed("position", Integer.toString(sorted.indexOf(gang) + 1)),
                    Placeholder.unparsed("amount", Integer.toString(gangs.membersOf(gang.id()).size())));
            menu.item(slot, item(swatch(gang.color()), text("gui-ranking-name", values),
                    lines("gui-ranking-entry", values)));
        });
        if (sorted.isEmpty()) {
            menu.item(22, item(Material.BARRIER, text("gang-list-empty"), List.of()));
        }
        back(menu, this::open);
        menu.open(player);
    }

    private void confirm(Player player, Component title, ItemStack subject,
                         Consumer<Player> yes, Consumer<Player> no) {
        Menu menu = menu("conferma", title);
        menu.item(GangLayout.SUBJECT_SLOT, subject);
        tile(menu, GangLayout.CONFIRM, Material.LIME_CONCRETE, "gui-confirm", "gui-confirm-lore", yes);
        tile(menu, GangLayout.CANCEL, Material.RED_CONCRETE, "gui-cancel", "gui-cancel-lore", no);
        menu.open(player);
    }

    // ---- mattoni dei menu ----

    private Menu menu(String background, Component title) {
        return new Menu(city.theme().menuTitle(background, title));
    }

    /** Azione valida solo se il giocatore è ancora davanti al contatto. */
    private Consumer<Player> guarded(Consumer<Player> action) {
        return player -> {
            if (!npc.isNear(player)) {
                player.closeInventory();
                city.send(player, "gang-npc-far");
                return;
            }
            action.accept(player);
        };
    }

    private BiConsumer<Player, List<String>> guarded(BiConsumer<Player, List<String>> action) {
        return (player, values) -> guarded(viewer -> action.accept(viewer, values)).accept(player);
    }

    /** Riapre un menu dopo un'operazione, se il giocatore è ancora lì. */
    private void reopen(Player player, Consumer<Player> next) {
        if (player.isOnline() && npc.isNear(player)) {
            next.accept(player);
        }
    }

    private void button(Menu menu, int slot, ItemStack item, Consumer<Player> action) {
        menu.button(slot, item, guarded(action));
    }

    /**
     * Un riquadro grande. Con la resource pack le caselle sono invisibili (il disegno è nello
     * sfondo); senza, si vede l'icona al centro. {@code action} nulla: riquadro spento.
     */
    private void tile(Menu menu, GangLayout.Tile tile, Material icon, String nameKey, String loreKey,
                      Consumer<Player> action, TagResolver... values) {
        Component name = text(nameKey, values);
        List<Component> lore = lines(loreKey, values);
        boolean drawn = city.theme().iconsEnabled();
        for (int row = tile.row(); row < tile.row() + tile.height(); row++) {
            for (int column = tile.column(); column < tile.column() + tile.width(); column++) {
                int slot = row * 9 + column;
                ItemStack item;
                if (drawn) {
                    item = item(Material.PAPER, name, lore);
                    ItemMeta meta = item.getItemMeta();
                    meta.setItemModel(INVISIBLE);
                    item.setItemMeta(meta);
                } else {
                    item = item(slot == tile.centerSlot() ? icon : Material.GRAY_STAINED_GLASS_PANE,
                            name, lore);
                }
                if (action == null) {
                    menu.item(slot, item);
                } else {
                    button(menu, slot, item, action);
                }
            }
        }
    }

    private void back(Menu menu, Consumer<Player> target) {
        tile(menu, GangLayout.BACK, Material.ARROW, "gui-back", "gui-back-lore", target);
    }

    private interface PageOpener {
        void open(Player player, int page);
    }

    private interface Entry<T> {
        void place(int slot, T value);
    }

    private <T> void paginate(Menu menu, List<T> values, int page, PageOpener opener, Entry<T> entry) {
        int pages = Math.max(1, (values.size() + GangLayout.LIST_SIZE - 1) / GangLayout.LIST_SIZE);
        int current = Math.max(0, Math.min(page, pages - 1));
        int from = current * GangLayout.LIST_SIZE;
        for (int i = from; i < Math.min(values.size(), from + GangLayout.LIST_SIZE); i++) {
            entry.place(GangLayout.LIST_START + i - from, values.get(i));
        }
        if (current > 0) {
            button(menu, GangLayout.PREVIOUS_SLOT, item(Material.ARROW, text("gui-previous"), List.of()),
                    player -> opener.open(player, current - 1));
        }
        if (current < pages - 1) {
            button(menu, GangLayout.NEXT_SLOT, item(Material.ARROW, text("gui-next"), List.of()),
                    player -> opener.open(player, current + 1));
        }
    }

    private void withTreasury(Player player, Gang gang, Consumer<Long> then) {
        city.await(player, city.bank().find(gang.account()), account -> {
            if (player.isOnline() && npc.isNear(player) && gangs.gang(gang.id()).isPresent()) {
                then.accept(account.map(Account::balanceCents).orElse(0L));
            }
        });
    }

    private Component text(String key, TagResolver... values) {
        return city.messages().get(key, values);
    }

    private List<Component> lines(String key, TagResolver... values) {
        return city.messages().lines(key, values);
    }

    private TagResolver price() {
        return Placeholder.unparsed("price", Money.format(actions.foundingCost()));
    }

    /** Il nero non si leggerebbe sullo sfondo scuro del titolo. */
    private static TextColor titleColor(GangColor color) {
        return color == GangColor.NERO ? NamedTextColor.GRAY : TextColor.color(color.rgb());
    }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        describe(meta, name, lore);
        item.setItemMeta(meta);
        return item;
    }

    private static void describe(ItemMeta meta, Component name, List<Component> lore) {
        meta.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        meta.lore(lore.stream()
                .map(line -> line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
                .toList());
        meta.addItemFlags(ItemFlag.values());
    }

    private static ItemStack head(UUID owner, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
        describe(meta, name, lore);
        item.setItemMeta(meta);
        return item;
    }

    /** Il campione del colore da scegliere. */
    private static Material swatch(GangColor color) {
        return switch (color) {
            case ROSSO -> Material.RED_WOOL;
            case ARANCIO -> Material.ORANGE_WOOL;
            case GIALLO -> Material.YELLOW_WOOL;
            case VERDE -> Material.LIME_WOOL;
            case AZZURRO -> Material.LIGHT_BLUE_WOOL;
            case VIOLA -> Material.PURPLE_WOOL;
            case BIANCO -> Material.WHITE_WOOL;
            case NERO -> Material.GRAY_WOOL;
        };
    }

    private ItemStack vestIcon(Component name, List<Component> lore) {
        ItemStack item = item(Material.LEATHER_CHESTPLATE, name, lore);
        if (city.theme().iconsEnabled()) {
            ItemMeta meta = item.getItemMeta();
            meta.setItemModel(GangActions.VEST);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** La pepita con il custom model data dell'arma: con la pack delle armi mostra il modello. */
    private static ItemStack weaponIcon(int model, Component name, List<Component> lore) {
        ItemStack item = item(Material.IRON_NUGGET, name, lore);
        if (model > 0) {
            ItemMeta meta = item.getItemMeta();
            CustomModelDataComponent data = meta.getCustomModelDataComponent();
            data.setFloats(List.of((float) model));
            meta.setCustomModelDataComponent(data);
            item.setItemMeta(meta);
        }
        return item;
    }
}
