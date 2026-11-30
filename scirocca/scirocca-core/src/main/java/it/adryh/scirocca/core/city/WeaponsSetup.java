package it.adryh.scirocca.core.city;

import it.adryh.scirocca.api.module.SciroccaModule;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Stream;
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
            List<String> added = copyMissing(source.toPath(), weapons);
            if (!added.isEmpty()) {
                city.plugin().getLogger().info("Armi installate in WeaponMechanics: " + added);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "wm reload");
                Weapons.forget();
            }
        } catch (IOException e) {
            city.plugin().getLogger().log(Level.SEVERE, "Impossibile installare le armi", e);
        }
    }

    /** Copia le sottocartelle di {@code source} che in {@code target} non ci sono ancora. */
    static List<String> copyMissing(Path source, Path target) throws IOException {
        List<String> added = new ArrayList<>();
        List<Path> folders;
        try (Stream<Path> entries = Files.list(source)) {
            folders = entries.filter(Files::isDirectory).sorted().toList();
        }
        for (Path folder : folders) {
            Path destination = target.resolve(folder.getFileName().toString());
            if (Files.exists(destination)) {
                continue;
            }
            List<Path> contents;
            try (Stream<Path> walk = Files.walk(folder)) {
                contents = walk.sorted().toList();
            }
            for (Path path : contents) {
                Path copy = destination.resolve(folder.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(copy);
                } else {
                    Files.copy(path, copy);
                }
            }
            added.add(folder.getFileName().toString());
        }
        return added;
    }
}
