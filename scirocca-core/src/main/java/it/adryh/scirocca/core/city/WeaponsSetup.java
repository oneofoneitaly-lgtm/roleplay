package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.module.SciroccaModule;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Prepara WeaponMechanics: dà a tutti il permesso di usare le armi, spegne l'invio della sua
 * resource pack e copia le armi di {@code plugins/SciroccaCore/armi}. I file lavora a server
 * avviato, quando WeaponMechanics ha già creato i suoi, e non tocca cartelle esistenti.
 */
public final class WeaponsSetup implements SciroccaModule, Listener {

    private static final long DELAY_TICKS = 100;
    /** Senza questo permesso WeaponMechanics lascia sparare solo agli OP. */
    private static final String USE_ALL = "weaponmechanics.use.*";

    private final City city;
    private final Map<UUID, PermissionAttachment> grants = new HashMap<>();
    private BukkitTask task;

    public WeaponsSetup(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "armi";
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        Bukkit.getOnlinePlayers().forEach(this::grant);
        task = Bukkit.getScheduler().runTaskLater(city.plugin(), this::prepare, DELAY_TICKS);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (task != null) {
            task.cancel();
            task = null;
        }
        grants.forEach((uuid, attachment) -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.removeAttachment(attachment);
            }
        });
        grants.clear();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        grant(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // Il permesso sparisce da solo con il giocatore.
        grants.remove(event.getPlayer().getUniqueId());
    }

    private void grant(Player player) {
        if (city.settings().flag("armi.permesso-per-tutti")) {
            grants.put(player.getUniqueId(), player.addAttachment(city.plugin(), USE_ALL, true));
        }
    }

    private void prepare() {
        Plugin mechanics = Bukkit.getPluginManager().getPlugin("WeaponMechanics");
        if (mechanics == null || !mechanics.isEnabled()) {
            List<String> missing = new ArrayList<>();
            for (String needed : List.of("MechanicsCore", "packetevents", "WeaponMechanics")) {
                if (!Bukkit.getPluginManager().isPluginEnabled(needed)) {
                    missing.add(needed);
                }
            }
            city.plugin().getLogger().warning("Armi non disponibili. Plugin mancanti o non avviati: "
                    + missing + ". Controlla la cartella plugins e gli errori qui sopra.");
            return;
        }
        Path data = mechanics.getDataFolder().toPath();
        boolean changed = false;
        try {
            if (city.settings().flag("armi.disattiva-pack-weaponmechanics")
                    && WeaponFiles.disableAutoPack(data.resolve("config.yml"))) {
                city.plugin().getLogger().info("Disattivato l'invio della resource pack di "
                        + "WeaponMechanics: sostituirebbe quella di Scirocca.");
                changed = true;
            }
            File source = new File(city.plugin().getDataFolder(), "armi");
            Path weapons = data.resolve("weapons");
            if (source.isDirectory() && Files.isDirectory(weapons)) {
                List<String> added = WeaponFiles.copyMissing(source.toPath(), weapons);
                if (!added.isEmpty()) {
                    city.plugin().getLogger().info("Armi installate in WeaponMechanics: " + added);
                    changed = true;
                }
            }
        } catch (IOException e) {
            city.plugin().getLogger().log(Level.SEVERE, "Impossibile preparare le armi", e);
        }
        Weapons.forget();
        List<String> missing = Weapons.missing(kitWeapons());
        if (!missing.isEmpty()) {
            city.plugin().getLogger().warning("Armi dei pacchetti gang non trovate: " + missing
                    + ". Copia la cartella 'adryh' in plugins/WeaponMechanics/weapons/ "
                    + "e usa /wm reload.");
        }
        if (changed) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "wm reload");
        }
    }

    private List<String> kitWeapons() {
        List<String> weapons = new ArrayList<>(
                city.settings().raw().getStringList("gang.kit.capo.armi"));
        weapons.addAll(city.settings().raw().getStringList("gang.kit.membro.armi"));
        return weapons.stream().distinct().toList();
    }
}
