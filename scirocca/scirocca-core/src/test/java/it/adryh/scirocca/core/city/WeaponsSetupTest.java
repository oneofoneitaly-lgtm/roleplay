package it.adryh.scirocca.core.city;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeaponsSetupTest {

    @Test
    void copiesOnlyMissingFolders() throws IOException {
        Path source = Files.createTempDirectory("armi");
        Path target = Files.createTempDirectory("weapons");
        Files.createDirectories(source.resolve("adryh"));
        Files.writeString(source.resolve("adryh").resolve("pistola.yml"), "nuovo");

        assertEquals(List.of("adryh"), WeaponsSetup.copyMissing(source, target));
        assertEquals("nuovo", Files.readString(target.resolve("adryh").resolve("pistola.yml")));

        Files.writeString(target.resolve("adryh").resolve("pistola.yml"), "modificato");
        assertEquals(List.of(), WeaponsSetup.copyMissing(source, target));
        assertEquals("modificato", Files.readString(target.resolve("adryh").resolve("pistola.yml")));
    }
}
