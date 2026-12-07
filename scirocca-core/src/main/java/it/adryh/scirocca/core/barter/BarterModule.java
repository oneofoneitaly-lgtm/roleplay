package it.adryh.scirocca.core.barter;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

/**
 * Il baratto: due giocatori vicini scambiano oggetti senza soldi. {@code /baratto <nick>} manda la richiesta,
 * l'altro scrive {@code /baratto accetta}. Si apre una finestra: a sinistra metti quello che offri, a destra vedi
 * l'offerta dell'altro; quando entrambi premono il blocco verde lo scambio avviene. Se uno chiude, ognuno si riprende
 * le sue cose.
 */
public final class BarterModule implements SciroccaModule, Listener, TabExecutor {

    private static final int SIZE = 54;
    private static final int CONFIRM_LEFT = 49;
    private static final int[] DIVIDER = {4, 13, 22, 31, 40, 49};

    private final City city;
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private int range = 8;
    private int expireSeconds = 30;

    public BarterModule(City city) {
        this.city = city;
    }

    private record Request(UUID from, long expires) { }

    /** Una finestra di baratto condivisa. Colonne 0-3 = offerta di {@code a}, 5-8 = offerta di {@code b}. */
    private static final class Session implements InventoryHolder {
        final UUID a;
        final UUID b;
        final Inventory inventory;
        boolean okA;
        boolean okB;
        boolean closing;

        Session(UUID a, UUID b, Component title) {
            this.a = a;
            this.b = b;
            this.inventory = Bukkit.createInventory(this, SIZE, title);
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        boolean ownSlot(UUID who, int slot) {
            int column = slot % 9;
            if (slot >= SIZE || column == 4) {
                return false;
            }
            return who.equals(a) ? column < 4 : column > 4;
        }
    }

    @Override
    public String id() {
        return "baratto";
    }

    @Override
    public void enable() {
        var raw = city.settings().raw();
        if (!raw.getBoolean("baratto.attivo")) {
            return;
        }
        range = Math.max(2, raw.getInt("baratto.distanza"));
        expireSeconds = Math.max(5, raw.getInt("baratto.scadenza"));
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("baratto", this);
    }

    @Override
    public void disable() {
        for (Session session : List.copyOf(sessions.values())) {
            cancel(session);
        }
        sessions.clear();
        requests.clear();
        HandlerList.unregisterAll(this);
        city.unbind("baratto");
    }

    private void info(CommandSender to, String text) {
        city.send(to, "role-info", Placeholder.unparsed("msg", text));
    }

    private void err(CommandSender to, String text) {
        city.send(to, "role-err", Placeholder.unparsed("msg", text));
    }

    // ---- comando ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            err(sender, "Solo in gioco.");
            return true;
        }
        if (args.length == 0) {
            info(player, "Uso: /baratto <nick> per proporre uno scambio, /baratto accetta o /baratto rifiuta.");
            return true;
        }
        String sub = args[0].toLowerCase();
        if (sub.equals("accetta")) {
            Request request = requests.remove(player.getUniqueId());
            Player from = request == null ? null : Bukkit.getPlayer(request.from());
            if (request == null || request.expires() < System.currentTimeMillis() || from == null) {
                err(player, "Nessuna richiesta di baratto in attesa.");
                return true;
            }
            if (sessions.containsKey(from.getUniqueId()) || sessions.containsKey(player.getUniqueId())) {
                err(player, "Uno di voi sta gia' barattando.");
                return true;
            }
            if (!close(from, player)) {
                err(player, "Siete troppo lontani per barattare.");
                return true;
            }
            open(from, player);
            return true;
        }
        if (sub.equals("rifiuta")) {
            Request request = requests.remove(player.getUniqueId());
            if (request != null) {
                Player from = Bukkit.getPlayer(request.from());
                if (from != null) {
                    err(from, player.getName() + " ha rifiutato il baratto.");
                }
            }
            info(player, "Richiesta rifiutata.");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(player) || !player.canSee(target)) {
            err(player, "Giocatore non trovato.");
            return true;
        }
        if (!close(player, target)) {
            err(player, "Devi essere vicino a " + target.getName() + " (entro " + range + " blocchi).");
            return true;
        }
        requests.put(target.getUniqueId(), new Request(player.getUniqueId(),
                System.currentTimeMillis() + expireSeconds * 1000L));
        info(player, "Richiesta di baratto inviata a " + target.getName() + ".");
        info(target, player.getName() + " vuole barattare con te. Scrivi /baratto accetta (o /baratto rifiuta).");
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> result = new java.util.ArrayList<>(City.playerNames(sender, args[0]));
        result.addAll(City.matching(List.of("accetta", "rifiuta"), args[0]));
        return result;
    }

    private boolean close(Player one, Player other) {
        return one.getWorld() == other.getWorld() && one.getLocation().distanceSquared(other.getLocation()) <= range * range;
    }

    // ---- finestra ----

    private static ItemStack named(Material material, String name, NamedTextColor color) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    private void open(Player a, Player b) {
        Session session = new Session(a.getUniqueId(), b.getUniqueId(), Component.text("Baratto: " + a.getName() + " / " + b.getName()));
        sessions.put(a.getUniqueId(), session);
        sessions.put(b.getUniqueId(), session);
        paint(session);
        a.openInventory(session.inventory);
        b.openInventory(session.inventory);
    }

    private void paint(Session session) {
        Inventory inv = session.inventory;
        ItemStack line = named(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int slot : DIVIDER) {
            inv.setItem(slot, line);
        }
        inv.setItem(CONFIRM_LEFT, null);
        inv.setItem(22, session.okA ? named(Material.LIME_STAINED_GLASS_PANE, "A ha confermato", NamedTextColor.GREEN)
                : named(Material.RED_STAINED_GLASS_PANE, "A non ha confermato", NamedTextColor.RED));
        inv.setItem(31, session.okB ? named(Material.LIME_STAINED_GLASS_PANE, "B ha confermato", NamedTextColor.GREEN)
                : named(Material.RED_STAINED_GLASS_PANE, "B non ha confermato", NamedTextColor.RED));
        inv.setItem(13, named(Material.PAPER, "A sinistra: offerta del primo, a destra: del secondo", NamedTextColor.GRAY));
        inv.setItem(CONFIRM_LEFT, named(Material.EMERALD_BLOCK, "CONFERMA (clic)", NamedTextColor.GREEN));
    }

    private void reset(Session session) {
        session.okA = false;
        session.okB = false;
        paint(session);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session session)
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        UUID who = player.getUniqueId();
        boolean top = event.getClickedInventory() == event.getView().getTopInventory();
        ClickType click = event.getClick();
        if (click == ClickType.DOUBLE_CLICK || click == ClickType.NUMBER_KEY || click == ClickType.SWAP_OFFHAND
                || click.isShiftClick()) {
            event.setCancelled(true);
            return;
        }
        if (!top) {
            return;
        }
        int slot = event.getSlot();
        if (slot == CONFIRM_LEFT) {
            event.setCancelled(true);
            if (who.equals(session.a)) {
                session.okA = true;
            } else {
                session.okB = true;
            }
            paint(session);
            if (session.okA && session.okB) {
                Bukkit.getScheduler().runTask(city.plugin(), () -> complete(session));
            }
            return;
        }
        if (!session.ownSlot(who, slot)) {
            event.setCancelled(true);
            return;
        }
        // Qualsiasi modifica all'offerta annulla le conferme.
        Bukkit.getScheduler().runTask(city.plugin(), () -> reset(session));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session session)
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        for (int slot : event.getRawSlots()) {
            if (slot < SIZE && !session.ownSlot(player.getUniqueId(), slot)) {
                event.setCancelled(true);
                return;
            }
        }
        Bukkit.getScheduler().runTask(city.plugin(), () -> reset(session));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Session session && !session.closing) {
            cancel(session);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        requests.remove(event.getPlayer().getUniqueId());
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            cancel(session);
        }
    }

    private void handBack(Session session, UUID owner, boolean leftSide) {
        Player player = Bukkit.getPlayer(owner);
        for (int slot = 0; slot < SIZE; slot++) {
            int column = slot % 9;
            if (column == 4 || (column < 4) != leftSide) {
                continue;
            }
            ItemStack item = session.inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            session.inventory.setItem(slot, null);
            if (player != null) {
                var left = player.getInventory().addItem(item);
                left.values().forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
            }
        }
    }

    private void end(Session session) {
        session.closing = true;
        sessions.remove(session.a);
        sessions.remove(session.b);
        for (UUID id : List.of(session.a, session.b)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.getOpenInventory().getTopInventory().getHolder() == session) {
                player.closeInventory();
            }
        }
    }

    private void cancel(Session session) {
        if (session.closing) {
            return;
        }
        handBack(session, session.a, true);
        handBack(session, session.b, false);
        end(session);
        for (UUID id : List.of(session.a, session.b)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                err(player, "Baratto annullato: ognuno si riprende le sue cose.");
            }
        }
    }

    private void complete(Session session) {
        if (session.closing) {
            return;
        }
        // Quello che offriva A va a B e viceversa.
        handBack(session, session.b, true);
        handBack(session, session.a, false);
        end(session);
        for (UUID id : List.of(session.a, session.b)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                info(player, "Baratto completato!");
            }
        }
    }
}
