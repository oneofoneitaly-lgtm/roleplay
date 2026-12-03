package it.adryh.scirocca.core.gui;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Un menu grafico: un inventario da sei righe in cui certi riquadri fanno qualcosa.
 * Dopo un clic utile il menu si ferma per un momento: di norma l'azione ne apre uno nuovo,
 * così un doppio clic non può comprare o pagare due volte.
 */
public final class Menu implements InventoryHolder {

    public static final int SIZE = 54;

    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();
    private boolean used;

    public Menu(Component title) {
        this.inventory = Bukkit.createInventory(this, SIZE, title);
    }

    /** Un oggetto da guardare. */
    public void item(int slot, ItemStack item) {
        inventory.setItem(slot, item);
        actions.remove(slot);
    }

    /** Un oggetto cliccabile. */
    public void button(int slot, ItemStack item, Consumer<Player> action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    /** Riattiva un menu rimasto aperto, per esempio dopo un'azione rifiutata. */
    void rearm() {
        used = false;
    }

    /** L'azione del riquadro, se il menu non è già in uso. */
    Optional<Consumer<Player>> take(int slot) {
        Consumer<Player> action = actions.get(slot);
        if (used || action == null) {
            return Optional.empty();
        }
        used = true;
        return Optional.of(action);
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
