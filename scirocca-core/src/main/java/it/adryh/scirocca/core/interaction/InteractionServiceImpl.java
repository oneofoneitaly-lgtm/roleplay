package it.adryh.scirocca.core.interaction;

import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.interaction.MenuAction;
import it.adryh.scirocca.api.text.Theme;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Sessioni dei menu e registro dei provider. Si usa solo dal thread principale. */
public final class InteractionServiceImpl implements InteractionService {

    private static final long CLICK_COOLDOWN_MILLIS = 250;

    private record Registration(String id, int priority, InspectionProvider provider) {
    }

    private final JavaPlugin plugin;
    private final Theme theme;
    private final NamespacedKey menuKey;
    private final List<Registration> providers = new ArrayList<>();
    private final Map<UUID, HologramMenu> sessions = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private boolean active;

    public InteractionServiceImpl(JavaPlugin plugin, Theme theme) {
        this.plugin = plugin;
        this.theme = theme;
        this.menuKey = new NamespacedKey(plugin, "menu");
    }

    @Override
    public void registerProvider(String id, int priority, InspectionProvider provider) {
        unregisterProvider(id);
        providers.add(new Registration(id, priority, provider));
        providers.sort(Comparator.comparingInt(Registration::priority).reversed());
    }

    @Override
    public void unregisterProvider(String id) {
        // I menu aperti possono contenere azioni del modulo che si sta spegnendo.
        if (providers.removeIf(registration -> registration.id().equals(id))) {
            closeAll();
        }
    }

    @Override
    public boolean open(Player viewer, InspectionTarget target) {
        if (!active || !viewer.hasPermission("scirocca.interazione")) {
            return false;
        }
        InspectionCard.Builder builder = InspectionCard.builder();
        for (Registration registration : List.copyOf(providers)) {
            try {
                registration.provider().contribute(viewer, target, builder);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Errore nel provider " + registration.id(), e);
            }
        }
        if (builder.isEmpty()) {
            return false;
        }
        close(viewer);
        HologramMenu menu = new HologramMenu(this, viewer, target);
        sessions.put(viewer.getUniqueId(), menu);
        menu.show(builder.build());
        viewer.playSound(viewer.getLocation(), "minecraft:block.amethyst_block.chime", 0.8f, 1.5f);
        return true;
    }

    @Override
    public void close(Player viewer) {
        HologramMenu menu = sessions.remove(viewer.getUniqueId());
        if (menu != null) {
            menu.destroy();
        }
    }

    void click(Player viewer, Entity clicked) {
        HologramMenu menu = sessions.get(viewer.getUniqueId());
        if (menu == null) {
            return;
        }
        MenuAction action = menu.actionFor(clicked.getUniqueId());
        if (action == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long previous = lastClick.put(viewer.getUniqueId(), now);
        if (previous != null && now - previous < CLICK_COOLDOWN_MILLIS) {
            return;
        }
        viewer.playSound(viewer.getLocation(), "minecraft:ui.button.click", 0.5f, 1.4f);
        try {
            action.onClick().accept(menu);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Errore in un'azione del menu", e);
            close(viewer);
        }
    }

    /**
     * Un ingombro (es. un ATM) può stare davanti ai pulsanti: se lo spettatore ne sta puntando uno,
     * il click sul bersaglio del menu vale come click sul pulsante.
     */
    boolean clickThrough(Player viewer, Object clicked) {
        HologramMenu menu = sessions.get(viewer.getUniqueId());
        if (menu == null || menu.hoveredHitbox() == null || !isTargetOf(menu.target(), clicked)) {
            return false;
        }
        Entity hitbox = Bukkit.getEntity(menu.hoveredHitbox());
        if (hitbox == null) {
            return false;
        }
        click(viewer, hitbox);
        return true;
    }

    private static boolean isTargetOf(InspectionTarget target, Object clicked) {
        if (target instanceof InspectionTarget.OfEntity(var entity)) {
            return entity.equals(clicked);
        }
        return ((InspectionTarget.OfBlock) target).block().equals(clicked);
    }

    void tick(int elapsed) {
        if (sessions.isEmpty()) {
            return;
        }
        int timeout = Math.max(5, plugin.getConfig().getInt("interaction.timeout-seconds", 20)) * 20;
        double distance = plugin.getConfig().getDouble("interaction.max-target-distance", 6.0);
        for (HologramMenu menu : List.copyOf(sessions.values())) {
            if (!menu.tick(elapsed, timeout, distance)) {
                close(menu.viewer());
            }
        }
    }

    void start() {
        active = true;
    }

    void stop() {
        active = false;
        closeAll();
        lastClick.clear();
    }

    void forget(Player player) {
        close(player);
        lastClick.remove(player.getUniqueId());
    }

    private void closeAll() {
        sessions.values().forEach(HologramMenu::destroy);
        sessions.clear();
    }

    boolean isMenuEntity(Entity entity) {
        return entity.getPersistentDataContainer().has(menuKey);
    }

    void later(Runnable task, long ticks) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskLater(plugin, task, ticks);
        }
    }

    Component closeLabel() {
        return theme.render("<muted>✕ Chiudi</muted>");
    }

    NamespacedKey menuKey() {
        return menuKey;
    }

    JavaPlugin plugin() {
        return plugin;
    }
}
