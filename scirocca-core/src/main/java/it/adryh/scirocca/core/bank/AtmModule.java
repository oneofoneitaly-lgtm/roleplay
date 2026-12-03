package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.MenuContext;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Items;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Carta bancaria e sportelli. Un ATM si apre solo con la propria carta, ancora valida,
 * tenuta nella mano principale.
 */
public final class AtmModule implements SciroccaModule, Listener, InspectionProvider {

    private static final String PROVIDER_ID = "scirocca:atm";
    private static final int MAX_TRANSFER_TARGETS = InspectionCard.MAX_ACTIONS - 1;

    /** Sportello aperto: vale finché la stessa carta resta in mano e non scade. */
    private record Grant(UUID cardId, InspectionTarget target, long expiresAt) {
    }

    private final City city;
    private final NamespacedKey atmKey;
    private final Map<UUID, Grant> grants = new HashMap<>();
    /** Giocatori con una richiesta al database in corso: evita doppie emissioni. */
    private final Set<UUID> busy = new HashSet<>();
    private BankActions actions;

    public AtmModule(City city) {
        this.city = city;
        this.atmKey = new NamespacedKey(city.plugin(), "atm");
    }

    @Override
    public String id() {
        return "atm";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("interaction", "bank");
    }

    @Override
    public void enable() {
        actions = new BankActions(city.plugin(), city.bank(), city.messages(), city.mainThread());
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.interactions().registerProvider(PROVIDER_ID, 60, this);
        city.bind("carta", new CardCommand());
        city.bind("atm", new AtmCommand());
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.interactions().unregisterProvider(PROVIDER_ID);
        city.unbind("carta", "atm");
        grants.clear();
        busy.clear();
    }

    // ---- carte ----

    /**
     * Emette una nuova carta per {@code owner}, invalidando le vecchie.
     * La prima è gratis; le successive hanno un costo pagato dal titolare.
     */
    public void issueCard(Player owner) {
        if (!busy.add(owner.getUniqueId())) {
            return;
        }
        city.await(owner, city.database().query(
                connection -> city.repository().countCards(connection, owner.getUniqueId()))
                .whenComplete((count, error) -> {
                    if (error != null) {
                        city.mainThread().execute(() -> busy.remove(owner.getUniqueId()));
                    }
                }), count -> {
            long fee = count == 0 ? 0 : city.settings().cents("carta.costo-sostituzione");
            if (fee <= 0) {
                createCard(owner, null);
                return;
            }
            TransferRequest payment = TransferRequest.of(AccountId.player(owner.getUniqueId()),
                    AccountId.TREASURY, fee, TransactionType.FEE, "Nuova carta");
            city.await(owner, city.bank().transfer(payment).whenComplete((result, error) ->
                    city.mainThread().execute(() -> {
                        if (error != null || !result.successful()) {
                            busy.remove(owner.getUniqueId());
                        }
                    })), result -> {
                if (result.successful()) {
                    createCard(owner, payment);
                } else {
                    city.send(owner, "bank-insufficient");
                }
            });
        });
    }

    private void createCard(Player owner, TransferRequest paidFee) {
        UUID cardId = UUID.randomUUID();
        city.database().transaction(connection -> city.repository()
                        .issueCard(connection, cardId, owner.getUniqueId(), System.currentTimeMillis()))
                .whenCompleteAsync((ignored, error) -> {
                    busy.remove(owner.getUniqueId());
                    if (error != null) {
                        city.plugin().getLogger().severe("Carta non emessa per " + owner.getName() + ": " + error);
                        if (paidFee != null) {
                            city.bank().transfer(TransferRequest.of(AccountId.TREASURY, paidFee.from(),
                                    paidFee.amountCents(), TransactionType.FEE, "Rimborso carta"));
                        }
                        city.send(owner, "city-error");
                        return;
                    }
                    if (!owner.isOnline()) {
                        return;
                    }
                    city.items().removeAll(owner, Items.CARD);
                    Items.give(owner, city.items().createCard(cardId,
                            city.messages().get("card-lore-owner",
                                    Placeholder.unparsed("player", owner.getName())),
                            city.messages().get("card-lore-number",
                                    Placeholder.unparsed("number", CardNumber.of(cardId)))));
                    city.send(owner, "card-issued");
                }, city.mainThread());
    }

    private void blockCard(Player owner) {
        grants.remove(owner.getUniqueId());
        city.await(owner, city.database().transaction(
                connection -> city.repository().blockCards(connection, owner.getUniqueId())), blocked -> {
            city.items().removeAll(owner, Items.CARD);
            city.send(owner, blocked > 0 ? "card-blocked" : "card-none");
        });
    }

    private final class CardCommand extends AtmSubcommands {
        @Override
        void run(Player player, String[] args) {
            String sub = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
            switch (sub) {
                case "richiedi" -> {
                    if (city.settings().flag("carta.autoservizio") || player.hasPermission(City.ADMIN)) {
                        issueCard(player);
                    } else {
                        city.send(player, "card-ask-banker");
                    }
                }
                case "blocca" -> blockCard(player);
                case "emetti" -> {
                    if (!player.hasPermission(City.ADMIN)) {
                        city.send(player, "no-permission");
                    } else if (args.length < 2) {
                        city.send(player, "card-usage");
                    } else {
                        Player target = city.onlinePlayer(player, args[1]);
                        if (target != null) {
                            issueCard(target);
                        }
                    }
                }
                default -> city.send(player, "card-usage");
            }
        }

        @Override
        List<String> options() {
            return List.of("richiedi", "blocca", "emetti");
        }
    }

    // ---- sportelli ----

    private final class AtmCommand extends AtmSubcommands {
        @Override
        void run(Player player, String[] args) {
            if (!player.hasPermission(City.ADMIN)) {
                city.send(player, "no-permission");
                return;
            }
            String sub = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
            switch (sub) {
                case "piazza" -> place(player);
                case "rimuovi" -> {
                    List<Entity> parts = nearestAtm(player);
                    parts.forEach(Entity::remove);
                    city.send(player, parts.isEmpty() ? "atm-none" : "atm-removed");
                }
                case "ruota" -> {
                    List<Entity> parts = nearestAtm(player);
                    parts.forEach(part -> part.setRotation(part.getLocation().getYaw() + 90, 0));
                    city.send(player, parts.isEmpty() ? "atm-none" : "atm-rotated");
                }
                default -> city.send(player, "atm-usage");
            }
        }

        @Override
        List<String> options() {
            return List.of("piazza", "rimuovi", "ruota");
        }
    }

    /** Piazza l'ATM al centro del blocco in cui si trova lo staff, rivolto verso di lui. */
    private void place(Player player) {
        Location feet = player.getLocation();
        Location base = new Location(feet.getWorld(), feet.getBlockX() + 0.5, feet.getBlockY(),
                feet.getBlockZ() + 0.5);
        float yaw = Math.floorMod(Math.round(feet.getYaw() / 90f) * 90 + 180, 360);
        String id = UUID.randomUUID().toString();

        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("scirocca", "atm"));
        model.setItemMeta(meta);

        Location center = base.clone().add(0, 0.5, 0);
        center.setYaw(yaw);
        base.getWorld().spawn(center, ItemDisplay.class, display -> {
            display.setItemStack(model);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.getPersistentDataContainer().set(atmKey, PersistentDataType.STRING, id);
        });
        base.getWorld().spawn(base, Interaction.class, hitbox -> {
            hitbox.setInteractionWidth(1.02f);
            hitbox.setInteractionHeight(1.9f);
            hitbox.setResponsive(true);
            hitbox.getPersistentDataContainer().set(atmKey, PersistentDataType.STRING, id);
        });
        city.send(player, "atm-placed");
    }

    /** Le due entità dell'ATM più vicino entro tre blocchi. */
    private List<Entity> nearestAtm(Player player) {
        List<Entity> found = new ArrayList<>(player.getWorld()
                .getNearbyEntities(player.getLocation(), 3, 3, 3).stream()
                .filter(entity -> atmId(entity) != null)
                .toList());
        if (found.isEmpty()) {
            return found;
        }
        found.sort(Comparator.comparingDouble(
                entity -> entity.getLocation().distanceSquared(player.getLocation())));
        String id = atmId(found.get(0));
        found.removeIf(entity -> !Objects.equals(atmId(entity), id));
        return found;
    }

    private String atmId(Entity entity) {
        return entity.getPersistentDataContainer().get(atmKey, PersistentDataType.STRING);
    }

    private boolean isTerminalBlock(Block block) {
        Material material = Material.matchMaterial(
                city.plugin().getConfig().getString("bank.terminal-block", "LODESTONE"));
        return block.getType() == (material == null ? Material.LODESTONE : material);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityClick(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction hitbox) || atmId(hitbox) == null) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            insertCard(event.getPlayer(), new InspectionTarget.OfEntity(hitbox));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || event.useInteractedBlock() == Event.Result.DENY
                || !isTerminalBlock(block)) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        // Con altri oggetti in mano il blocco si comporta normalmente (es. bussola).
        if (city.items().is(held, Items.CARD) || (held.getType().isAir() && player.isSneaking())) {
            event.setCancelled(true);
            insertCard(player, new InspectionTarget.OfBlock(block));
        }
    }

    private void insertCard(Player player, InspectionTarget target) {
        UUID cardId = city.items().cardId(player.getInventory().getItemInMainHand());
        if (cardId == null) {
            city.send(player, "card-required");
            player.playSound(player.getLocation(), "minecraft:block.note_block.bass", 0.7f, 0.7f);
            return;
        }
        if (!busy.add(player.getUniqueId())) {
            return;
        }
        city.await(player, city.database().query(connection -> city.repository()
                .isCardValid(connection, cardId, player.getUniqueId()))
                .whenComplete((valid, error) ->
                        city.mainThread().execute(() -> busy.remove(player.getUniqueId()))), valid -> {
            if (!player.isOnline()) {
                return;
            }
            if (!valid) {
                city.send(player, "card-refused");
                player.playSound(player.getLocation(), "minecraft:block.note_block.bass", 0.7f, 0.7f);
                return;
            }
            long seconds = Math.max(15, city.settings().number("atm.sessione-secondi"));
            grants.put(player.getUniqueId(),
                    new Grant(cardId, target, System.currentTimeMillis() + seconds * 1000));
            city.interactions().open(player, target);
        });
    }

    /** Vero se lo spettatore ha ancora diritto a usare lo sportello che sta guardando. */
    private boolean authorized(Player viewer, InspectionTarget target) {
        Grant grant = grants.get(viewer.getUniqueId());
        return grant != null
                && grant.expiresAt() > System.currentTimeMillis()
                && grant.target().equals(target)
                && grant.cardId().equals(city.items().cardId(viewer.getInventory().getItemInMainHand()));
    }

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (!authorized(viewer, target)) {
            return;
        }
        card.title(city.messages().get("terminal-title"))
                .line(city.messages().get("terminal-subtitle"))
                .action(city.messages().get("menu-balance"), guarded(this::showBalance))
                .action(city.messages().get("menu-history"), guarded(this::showHistory))
                .action(city.messages().get("menu-transfer"), guarded(this::showRecipients))
                .action(city.messages().get("menu-block-card"), guarded(menu -> {
                    Player player = menu.viewer();
                    menu.close();
                    blockCard(player);
                }));
    }

    /** Ricontrolla la carta a ogni click: può essere stata tolta di mano o bloccata. */
    private java.util.function.Consumer<MenuContext> guarded(java.util.function.Consumer<MenuContext> action) {
        return menu -> {
            if (authorized(menu.viewer(), menu.target())) {
                action.accept(menu);
            } else {
                city.send(menu.viewer(), "card-required");
                menu.close();
            }
        };
    }

    private void showBalance(MenuContext menu) {
        menu.show(loading());
        actions.balance(menu.viewer(), account -> menu.show(InspectionCard.builder()
                .title(city.messages().get("terminal-title"))
                .line(city.messages().get("terminal-balance",
                        Placeholder.unparsed("balance", Money.format(account.balanceCents()))))
                .action(city.messages().get("menu-back"), this::reopen)
                .build()));
    }

    private void showHistory(MenuContext menu) {
        menu.show(loading());
        actions.history(menu.viewer(), lines -> {
            List<Component> content = lines.isEmpty()
                    ? List.of(city.messages().get("bank-history-empty")) : lines;
            InspectionCard.Builder card = InspectionCard.builder().title(city.messages().get("terminal-title"));
            content.forEach(card::line);
            menu.show(card.action(city.messages().get("menu-back"), this::reopen).build());
        });
    }

    private void showRecipients(MenuContext menu) {
        Player viewer = menu.viewer();
        InspectionCard.Builder card = InspectionCard.builder()
                .title(city.messages().get("transfer-title"));
        List<? extends Player> others = Bukkit.getOnlinePlayers().stream()
                .filter(other -> !other.equals(viewer) && viewer.canSee(other))
                .sorted(Comparator.comparing(Player::getName))
                .limit(MAX_TRANSFER_TARGETS)
                .toList();
        card.line(city.messages().get(others.isEmpty() ? "transfer-nobody" : "transfer-hint"));
        others.forEach(other -> card.action(Component.text(other.getName()),
                guarded(context -> showAmounts(context, other))));
        menu.show(card.action(city.messages().get("menu-back"), this::reopen).build());
    }

    private void showAmounts(MenuContext menu, Player recipient) {
        InspectionCard.Builder card = InspectionCard.builder()
                .title(city.messages().get("pay-title", Placeholder.unparsed("player", recipient.getName())))
                .line(city.messages().get("pay-choose"));
        city.plugin().getConfig().getStringList("bank.quick-amounts").stream()
                .map(Money::parse)
                .filter(amount -> amount.isPresent() && amount.getAsLong() > 0)
                .mapToLong(OptionalLong::getAsLong)
                .limit(MAX_TRANSFER_TARGETS)
                .forEach(cents -> card.action(
                        city.messages().get("menu-amount", Placeholder.unparsed("amount", Money.format(cents))),
                        guarded(context -> showConfirmation(context, recipient, cents))));
        menu.show(card.action(city.messages().get("menu-back"), this::reopen).build());
    }

    private void showConfirmation(MenuContext menu, Player recipient, long cents) {
        // Un solo id per conferma: due click pagano una volta sola.
        TransferRequest request = TransferRequest.of(
                AccountId.player(menu.viewer().getUniqueId()),
                AccountId.player(recipient.getUniqueId()),
                cents, TransactionType.PAYMENT, "Bonifico da ATM");
        menu.show(InspectionCard.builder()
                .title(city.messages().get("confirm-title"))
                .line(city.messages().get("confirm-amount",
                        Placeholder.unparsed("amount", Money.format(cents))))
                .line(city.messages().get("confirm-recipient",
                        Placeholder.unparsed("player", recipient.getName())))
                .action(city.messages().get("menu-confirm"), guarded(context -> {
                    Player viewer = context.viewer();
                    context.close();
                    actions.pay(viewer, request, recipient.getName());
                }))
                .action(city.messages().get("menu-back"), this::reopen)
                .build());
    }

    private InspectionCard loading() {
        return InspectionCard.builder().title(city.messages().get("loading")).build();
    }

    private void reopen(MenuContext menu) {
        Player viewer = menu.viewer();
        InspectionTarget target = menu.target();
        menu.close();
        city.interactions().open(viewer, target);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        grants.remove(event.getPlayer().getUniqueId());
    }

    /** Base comune dei due comandi del modulo. */
    private abstract class AtmSubcommands implements org.bukkit.command.TabExecutor {
        abstract void run(Player player, String[] args);

        abstract List<String> options();

        @Override
        public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                                 String label, String[] args) {
            if (sender instanceof Player player) {
                run(player, args);
            } else {
                city.send(sender, "players-only");
            }
            return true;
        }

        @Override
        public List<String> onTabComplete(org.bukkit.command.CommandSender sender,
                                          org.bukkit.command.Command command, String label, String[] args) {
            if (args.length == 1) {
                return City.matching(options(), args[0]);
            }
            return args.length == 2 ? City.playerNames(sender, args[1]) : List.of();
        }
    }
}
