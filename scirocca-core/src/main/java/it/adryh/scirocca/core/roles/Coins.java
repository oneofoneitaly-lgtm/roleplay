package it.adryh.scirocca.core.roles;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Il denaro del villaggio: monete d'oro (soldo nero) e lingotti forgiati (denaro vero). */
public final class Coins {

    private final NamespacedKey coinKey;
    private final NamespacedKey ingotKey;
    private final NamespacedKey pouchKey;
    private final NamespacedKey pouchIdKey;
    private final NamespacedKey pouchDataKey;

    public Coins(JavaPlugin plugin) {
        this.coinKey = new NamespacedKey(plugin, "moneta");
        this.ingotKey = new NamespacedKey(plugin, "lingotto");
        this.pouchKey = new NamespacedKey(plugin, "sacchetto");
        this.pouchIdKey = new NamespacedKey(plugin, "sacchetto_id");
        this.pouchDataKey = new NamespacedKey(plugin, "sacchetto_dati");
    }

    public ItemStack coin(int amount) {
        return make(Material.GOLD_NUGGET, amount, coinKey, "Moneta d'oro", "Soldo nero: falla forgiare da un fabbro.",
                "moneta");
    }

    public ItemStack ingot(int amount) {
        return make(Material.GOLD_INGOT, amount, ingotKey, "Lingotto forgiato",
                "Denaro vero: depositalo con /deposita.", "lingotto");
    }

    /** Un sacchetto vuoto: contiene solo monete d'oro. */
    public ItemStack pouch() {
        ItemStack stack = make(Material.LEATHER, 1, pouchKey, "Sacchetto di monete",
                "Tasto destro per aprirlo. Contiene solo monete d'oro.", "sacchetto");
        ItemMeta meta = stack.getItemMeta();
        meta.setMaxStackSize(1);
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack make(Material material, int amount, NamespacedKey key, String name, String lore,
                           String model) {
        ItemStack stack = new ItemStack(material, amount);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("scirocca", model));
        meta.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text(lore, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    private static boolean has(ItemStack stack, NamespacedKey key) {
        return stack != null && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public boolean isCoin(ItemStack stack) {
        return has(stack, coinKey);
    }

    public boolean isIngot(ItemStack stack) {
        return has(stack, ingotKey);
    }

    public boolean isPouch(ItemStack stack) {
        return has(stack, pouchKey);
    }

    /** Oggetti che non devono finire nelle ricette. */
    public boolean isMoney(ItemStack stack) {
        return isCoin(stack) || isIngot(stack) || isPouch(stack);
    }

    /** L'identificativo del sacchetto, o null se non è mai stato aperto. */
    public String pouchId(ItemStack stack) {
        return stack.getItemMeta().getPersistentDataContainer().get(pouchIdKey, PersistentDataType.STRING);
    }

    public byte[] pouchData(ItemStack stack) {
        return stack.getItemMeta().getPersistentDataContainer().get(pouchDataKey, PersistentDataType.BYTE_ARRAY);
    }

    /** Scrive identificativo, contenuto e riga "Contiene" nel sacchetto. */
    public void writePouch(ItemStack stack, String id, byte[] data, int coinCount) {
        ItemMeta meta = stack.getItemMeta();
        var container = meta.getPersistentDataContainer();
        container.set(pouchIdKey, PersistentDataType.STRING, id);
        if (data != null) {
            container.set(pouchDataKey, PersistentDataType.BYTE_ARRAY, data);
        }
        meta.lore(List.of(
                Component.text("Contiene " + coinCount + " monete d'oro.", NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Tasto destro per aprirlo. Contiene solo monete d'oro.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        stack.setItemMeta(meta);
    }

    public int count(PlayerInventory inventory, boolean ingots) {
        int total = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ingots ? isIngot(stack) : isCoin(stack)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** Toglie {@code amount} pezzi dall'inventario (se ce ne sono abbastanza). */
    public void remove(PlayerInventory inventory, boolean ingots, int amount) {
        int left = amount;
        for (int slot = 0; slot < inventory.getSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!(ingots ? isIngot(stack) : isCoin(stack))) {
                continue;
            }
            int take = Math.min(left, stack.getAmount());
            left -= take;
            if (take == stack.getAmount()) {
                inventory.setItem(slot, null);
            } else {
                stack.setAmount(stack.getAmount() - take);
            }
        }
    }

    /** Mette nell'inventario; ciò che non entra cade a terra. */
    public static void give(org.bukkit.entity.Player player, ItemStack stack) {
        player.getInventory().addItem(stack).values()
                .forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
    }
}
