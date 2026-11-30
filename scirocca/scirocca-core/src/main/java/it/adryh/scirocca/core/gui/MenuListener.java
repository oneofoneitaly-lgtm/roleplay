package it.adryh.scirocca.core.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Blocca ogni spostamento di oggetti nei menu ed esegue le azioni al tick successivo. */
public final class MenuListener implements Listener {

    private static final long REARM_TICKS = 20;

    private final JavaPlugin plugin;

    public MenuListener(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        // Anche i clic nel proprio inventario: con Maiusc finirebbero nel menu.
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (!(event.getWhoClicked() instanceof Player player) || slot < 0 || slot >= Menu.SIZE
                || !(event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            return;
        }
        // Aprire o chiudere inventari dentro l'evento di clic non è sicuro.
        menu.take(slot).ifPresent(action -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == menu) {
                action.accept(player);
                Bukkit.getScheduler().runTaskLater(plugin, menu::rearm, REARM_TICKS);
            }
        }));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }

    /** Chiude i menu rimasti aperti quando il modulo si spegne. */
    public static void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) {
                player.closeInventory();
            }
        }
    }
}
