package it.adryh.scirocca.core.city;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Lavoro sui file di WeaponMechanics. Non usa Bukkit, così si può provare nei test. */
final class WeaponFiles {

    private WeaponFiles() {
    }

    private static final Pattern AUTO_PACK =
            Pattern.compile("(?m)^([ \\t]*Automatically_Send_To_Player:[ \\t]*)true\\b");

    /**
     * Spegne nel config.yml di WeaponMechanics l'invio automatico della sua resource pack,
     * lasciando invariato tutto il resto. Vero se il file è stato modificato.
     */
    static boolean disableAutoPack(Path config) throws IOException {
        if (!Files.isRegularFile(config)) {
            return false;
        }
        String text = Files.readString(config);
        String changed = AUTO_PACK.matcher(text).replaceAll("$1false");
        if (changed.equals(text)) {
            return false;
        }
        Files.writeString(config, changed);
        return true;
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
