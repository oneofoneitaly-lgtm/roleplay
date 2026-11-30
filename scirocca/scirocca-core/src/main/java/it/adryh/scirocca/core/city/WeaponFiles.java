package it.adryh.scirocca.core.city;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Copia dei file delle armi. Non usa Bukkit, così si può provare nei test. */
final class WeaponFiles {

    private WeaponFiles() {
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
