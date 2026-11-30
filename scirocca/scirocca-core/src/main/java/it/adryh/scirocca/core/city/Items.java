package it.adryh.scirocca.core.city;

import it.adryh.scirocca.core.text.Messages;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Gli oggetti della città: carta di base "paper" con modello della resource pack.
 * Il tipo è scritto nei dati dell'oggetto, quindi rinominarlo non basta a falsificarlo.
 */
public final class Items {

    public static final String CARD = "carta";
    public static final String DOCUMENT = "documento";
    public static final String HANDCUFFS = "manette";
    public static final String MEDKIT = "medkit";

    private static final String MODEL_NAMESPACE = "scirocca";

    private final Messages messages;
    private final NamespacedKey typeKey;
    private final NamespacedKey cardKey;

    public Items(JavaPlugin plugin, Messages messages) {
        this.messages = messages;
        this.typeKey = new NamespacedKey(plugin, "item");
        this.cardKey = new NamespacedKey(plugin, "card");
    }

    public static boolean isKnown(String type) {
        return List.of(CARD, DOCUMENT, HANDCUFFS, MEDKIT).contains(type);
    }

    public ItemStack create(String type, Component... lore) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.get("item-" + type).decoration(TextDecoration.ITALIC, false));
        meta.lore(java.util.Arrays.stream(lore)
                .map(line -> line.decoration(TextDecoration.ITALIC, false))
                .toList());
        meta.setItemModel(new NamespacedKey(MODEL_NAMESPACE, type));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createCard(UUID cardId, Component... lore) {
        ItemStack item = create(CARD, lore);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(cardKey, PersistentDataType.STRING, cardId.toString());
        item.setItemMeta(meta);
        return item;
    }

    public boolean is(ItemStack item, String type) {
        return type.equals(typeOf(item));
    }

    /** @return il tipo dell'oggetto, oppure {@code null} se non è un oggetto della città */
    public String typeOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
    }

    /** @return l'identificativo della carta, oppure {@code null} */
    public UUID cardId(ItemStack item) {
        if (!is(item, CARD)) {
            return null;
        }
        String value = item.getItemMeta().getPersistentDataContainer().get(cardKey, PersistentDataType.STRING);
        return value == null ? null : UUID.fromString(value);
    }

    public boolean carries(Player player, String type) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (is(item, type)) {
                return true;
            }
        }
        return false;
    }

    public void removeAll(Player player, String type) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (is(contents[slot], type)) {
                inventory.setItem(slot, null);
            }
        }
    }

    /** Mette l'oggetto in inventario, o a terra se è pieno. */
    public static void give(Player player, ItemStack item) {
        player.getInventory().addItem(item).values()
                .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
    }
}
