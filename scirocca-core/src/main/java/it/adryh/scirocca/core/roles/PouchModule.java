package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.jetbrains.annotations.NotNull;

/**
 * I sacchetti di monete: un oggetto di cuoio che si apre con il tasto destro e contiene solo monete
 * d'oro (così non occupano tutto l'inventario). Li cuce il sarto con 6 pezzi di cuoio e uno spago.
 */
public final class PouchModule implements SciroccaModule, Listener {

    private static final int ROWS = 3;

    /** Il contenitore dell'inventario del sacchetto aperto. */
    private static final class PouchHolder implements InventoryHolder {
        private final String id;
        private Inventory inventory;

        PouchHolder(String id) {
            this.id = id;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final City city;
    private final JobService jobs;
    private final Coins coins;
    private final NamespacedKey recipeKey;
    /** Sacchetti aperti: identificativo → giocatore, così nessuno lo apre due volte. */
    private final Map<String, UUID> open = new HashMap<>();

    public PouchModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
        this.coins = new Coins(city.plugin());
        this.recipeKey = new NamespacedKey(city.plugin(), "sacchetto");
    }

    @Override
    public String id() {
        return "sacchetti";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, coins.pouch());
        recipe.shape(" S ", "L L", "LLL");
        recipe.setIngredient('S', Material.STRING);
        recipe.setIngredient('L', Material.LEATHER);
        Bukkit.removeRecipe(recipeKey);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("sacchetto", new PlayerCommand(city, (player, args) -> {
            if (player.hasPermission(City.ADMIN)) {
                Coins.give(player, coins.pouch());
            } else {
                city.send(player, "no-permission");
            }
        }, (player, args) -> List.of()));
    }

    @Override
    public void disable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof PouchHolder) {
                player.closeInventory();
            }
        }
        HandlerList.unregisterAll(this);
        Bukkit.removeRecipe(recipeKey);
        city.unbind("sacchetto");
        open.clear();
    }

    private void tell(Player player, String text) {
        city.send(player, "role-info", Placeholder.unparsed("msg", text));
    }

    // ---- creazione ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (event.getRecipe() != null && coins.isPouch(event.getRecipe().getResult())
                && event.getWhoClicked() instanceof Player player && !player.hasPermission(City.ADMIN)
                && !jobs.of(player.getUniqueId()).id().equals("sarto")) {
            event.setCancelled(true);
            player.sendActionBar(city.messages().get("work-gate", Placeholder.unparsed("need", "Sarto")));
        }
    }

    // ---- apertura ----

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if ((event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)
                || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!coins.isPouch(held)) {
            return;
        }
        event.setCancelled(true);
        String id = coins.pouchId(held);
        byte[] data = coins.pouchData(held);
        if (id == null) {
            id = UUID.randomUUID().toString();
            coins.writePouch(held, id, null, 0);
            player.getInventory().setItemInMainHand(held);
        }
        UUID current = open.get(id);
        if (current != null && !current.equals(player.getUniqueId())) {
            Player other = Bukkit.getPlayer(current);
            if (other != null && other.getOpenInventory().getTopInventory().getHolder() instanceof PouchHolder) {
                tell(player, "Qualcuno sta già frugando in questo sacchetto.");
                return;
            }
        }
        PouchHolder holder = new PouchHolder(id);
        Inventory inventory = Bukkit.createInventory(holder, ROWS * 9, Component.text("Sacchetto di monete"));
        holder.inventory = inventory;
        if (data != null && data.length > 0) {
            for (ItemStack stack : ItemStack.deserializeItemsFromBytes(data)) {
                if (stack != null && coins.isCoin(stack)) {
                    inventory.addItem(stack);
                }
            }
        }
        open.put(id, player.getUniqueId());
        player.openInventory(inventory);
    }

    // ---- uso ----

    private static boolean isPouchInventory(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof PouchHolder;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!isPouchInventory(top) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        boolean inTop = top.equals(event.getClickedInventory());
        ClickType click = event.getClick();
        ItemStack incoming = null;
        if (inTop) {
            if (click == ClickType.NUMBER_KEY) {
                incoming = player.getInventory().getItem(event.getHotbarButton());
            } else if (click == ClickType.SWAP_OFFHAND) {
                incoming = player.getInventory().getItemInOffHand();
            } else {
                incoming = event.getCursor();
            }
        } else if (click.isShiftClick() && event.getClickedInventory() != null) {
            incoming = event.getCurrentItem();
        }
        if (incoming != null && !incoming.getType().isAir() && !coins.isCoin(incoming)) {
            event.setCancelled(true);
            player.sendActionBar(city.messages().get("role-err", Placeholder.unparsed("msg",
                    "Nel sacchetto entrano solo monete d'oro.")));
            return;
        }
        sync(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!isPouchInventory(top) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        boolean touchesTop = event.getRawSlots().stream().anyMatch(slot -> slot < top.getSize());
        if (touchesTop && !coins.isCoin(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }
        sync(player);
    }

    /** Salva subito il contenuto nell'oggetto (al tick dopo il clic): un crash non fa duplicare monete. */
    private void sync(Player player) {
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof PouchHolder holder) {
                store(player, holder.id, top);
            }
        });
    }

    /** Scrive il contenuto nel sacchetto con quell'identificativo; falso se il giocatore non lo ha più. */
    private boolean store(Player player, String id, Inventory contents) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (coins.isPouch(stack) && id.equals(coins.pouchId(stack))) {
                int total = 0;
                for (ItemStack content : contents.getContents()) {
                    if (content != null && coins.isCoin(content)) {
                        total += content.getAmount();
                    }
                }
                coins.writePouch(stack, id, ItemStack.serializeItemsAsBytes(contents.getContents()), total);
                inventory.setItem(slot, stack);
                return true;
            }
        }
        return false;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Inventory inventory = event.getInventory();
        if (!(inventory.getHolder() instanceof PouchHolder holder) || !(event.getPlayer() instanceof Player player)) {
            return;
        }
        open.remove(holder.id, player.getUniqueId());
        if (!store(player, holder.id, inventory)) {
            // Il sacchetto non è più con lui: le monete tornano nelle sue tasche.
            for (ItemStack stack : inventory.getContents()) {
                if (stack != null && !stack.getType().isAir()) {
                    Coins.give(player, stack);
                }
            }
            inventory.clear();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getOpenInventory().getTopInventory().getHolder() instanceof PouchHolder) {
            event.getPlayer().closeInventory();
        }
    }
}
