package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.module.SciroccaModule;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Mette le armi di {@code plugins/SciroccaCore/armi} in WeaponMechanics. Lo fa a server
 * avviato, quando WeaponMechanics ha già creato i suoi file, e non tocca cartelle esistenti:
 * le modifiche fatte a mano restano.
 */
public final class WeaponsSetup implements SciroccaModule {

    private static final long DELAY_TICKS = 100;

    private final City city;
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
        task = Bukkit.getScheduler().runTaskLater(city.plugin(), this::install, DELAY_TICKS);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void install() {
        File source = new File(city.plugin().getDataFolder(), "armi");
        if (!source.isDirectory()) {
            return;
        }
        Plugin mechanics = Bukkit.getPluginManager().getPlugin("WeaponMechanics");
        if (mechanics == null || !mechanics.isEnabled()) {
            city.plugin().getLogger().warning(
                    "Armi non installate: WeaponMechanics manca o non si e' avviato.");
            return;
        }
        Path weapons = mechanics.getDataFolder().toPath().resolve("weapons");
        if (!Files.isDirectory(weapons)) {
            city.plugin().getLogger().warning(
                    "Armi non installate: " + weapons + " non esiste ancora. Riavvia il server.");
            return;
        }
        try {
            List<String> added = WeaponFiles.copyMissing(source.toPath(), weapons);
            if (!added.isEmpty()) {
                city.plugin().getLogger().info("Armi installate in WeaponMechanics: " + added);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "wm reload");
                Weapons.forget();
            }
        } catch (IOException e) {
            city.plugin().getLogger().log(Level.SEVERE, "Impossibile installare le armi", e);
        }
    }
}
