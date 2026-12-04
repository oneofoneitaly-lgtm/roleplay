package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.gui.MenuListener;
import it.adryh.scirocca.core.jobs.JobService;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Chi entra sa cosa fare: al primo ingresso si apre il libro di benvenuto (rileggibile con /guida),
 * e ogni volta che si cambia mestiere arriva il consiglio su come lavorare e con chi scambiare.
 */
public final class GuidaModule implements SciroccaModule, Listener {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final City city;
    private final JobService jobs;
    private final NamespacedKey seen;
    private final Map<UUID, String> lastJob = new HashMap<>();
    private final Map<UUID, Long> joined = new HashMap<>();
    private final Map<String, String> tips = new HashMap<>();
    private final List<Component> pages = new ArrayList<>();
    private String title = "Guida";
    private String fallback = "";
    private BukkitTask ticker;
    private GuidaMenus menus;
    private MenuListener menuListener;

    public GuidaModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
        this.seen = new NamespacedKey(city.plugin(), "guida_vista");
    }

    @Override
    public String id() {
        return "guida";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        var config = CitySettings.load(city.plugin(), "guida.yml").raw();
        title = config.getString("titolo", "Guida");
        fallback = config.getString("predefinito", "");
        pages.clear();
        for (String page : config.getStringList("pagine")) {
            pages.add(MINI.deserialize(page));
        }
        menus = new GuidaMenus(city);
        // Un guida.yml vecchio non ha la sezione menu: si usa quella del jar.
        menus.load((config.contains("menu", true) ? config : bundled(config)).getConfigurationSection("menu"));
        menuListener = new MenuListener(city.plugin());
        Bukkit.getPluginManager().registerEvents(menuListener, city.plugin());
        tips.clear();
        ConfigurationSection section = config.getConfigurationSection("mestieri");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                tips.put(id, section.getString(id, ""));
            }
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("guida", new PlayerCommand(city, this::command,
                (player, args) -> City.matching(List.of("lavoro", "libro"), args[args.length - 1])));
        ticker = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::watchJobs, 40, 40);
        for (Player player : Bukkit.getOnlinePlayers()) {
            lastJob.put(player.getUniqueId(), jobs.of(player.getUniqueId()).id());
        }
    }

    private YamlConfiguration bundled(YamlConfiguration fallback) {
        try (InputStream in = city.plugin().getResource("guida.yml")) {
            if (in != null) {
                return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile leggere guida.yml del jar: " + exception.getMessage());
        }
        return fallback;
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        if (menuListener != null) {
            HandlerList.unregisterAll(menuListener);
            menuListener = null;
        }
        city.unbind("guida");
        lastJob.clear();
        joined.clear();
    }

    private void command(Player player, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("lavoro")) {
            tip(player);
        } else if (args.length > 0 && args[0].equalsIgnoreCase("libro")) {
            openBook(player);
        } else if (menus != null && !menus.isEmpty()) {
            menus.open(player);
        } else {
            openBook(player);
        }
    }

    private void openBook(Player player) {
        if (!pages.isEmpty()) {
            player.openBook(Book.book(Component.text(title), Component.text("Scirocca"), pages));
        }
    }

    private void tip(Player player) {
        String id = jobs.of(player.getUniqueId()).id();
        String text = tips.getOrDefault(id, fallback);
        if (!text.isEmpty()) {
            city.send(player, "role-info", Placeholder.unparsed("msg", text));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        joined.put(player.getUniqueId(), System.currentTimeMillis());
        if (player.getPersistentDataContainer().has(seen, PersistentDataType.BYTE)) {
            return;
        }
        player.getPersistentDataContainer().set(seen, PersistentDataType.BYTE, (byte) 1);
        Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
            if (!player.isOnline()) {
                return;
            }
            player.showTitle(Title.title(MINI.deserialize("<dark_red><bold>Benvenuto a Scirocca</bold>"),
                    MINI.deserialize("<gray>Scegli un mestiere e fatti un nome"),
                    Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            command(player, new String[0]);
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastJob.remove(event.getPlayer().getUniqueId());
        joined.remove(event.getPlayer().getUniqueId());
    }

    /** Quando il mestiere cambia, arriva il consiglio (non subito dopo l'ingresso: il lavoro si carica). */
    private void watchJobs() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            String current = jobs.of(player.getUniqueId()).id();
            String previous = lastJob.put(player.getUniqueId(), current);
            if (previous != null && !previous.equals(current)
                    && now - joined.getOrDefault(player.getUniqueId(), 0L) > 15_000L) {
                tip(player);
            }
        }
    }
}
