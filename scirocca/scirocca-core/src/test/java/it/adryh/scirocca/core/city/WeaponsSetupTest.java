package it.adryh.scirocca.core.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeaponsSetupTest {

    @Test
    void turnsOffOnlyTheAutomaticPack() throws IOException {
        Path config = Files.createTempFile("config", ".yml");
        String text = "Resource_Pack_Download:\n  Enabled: true # nota\n"
                + "  Automatically_Send_To_Player: true\n  Force_Player_Download: false\n";
        Files.writeString(config, text);

        assertTrue(WeaponFiles.disableAutoPack(config));
        assertEquals(text.replace("To_Player: true", "To_Player: false"), Files.readString(config));
        assertFalse(WeaponFiles.disableAutoPack(config));
        assertFalse(WeaponFiles.disableAutoPack(config.resolveSibling("assente.yml")));
    }

    @Test
    void copiesOnlyMissingFolders() throws IOException {
        Path source = Files.createTempDirectory("armi");
        Path target = Files.createTempDirectory("weapons");
        Files.createDirectories(source.resolve("adryh"));
        Files.writeString(source.resolve("adryh").resolve("pistola.yml"), "nuovo");

        assertEquals(List.of("adryh"), WeaponFiles.copyMissing(source, target));
        assertEquals("nuovo", Files.readString(target.resolve("adryh").resolve("pistola.yml")));

        Files.writeString(target.resolve("adryh").resolve("pistola.yml"), "modificato");
        assertEquals(List.of(), WeaponFiles.copyMissing(source, target));
        assertEquals("modificato", Files.readString(target.resolve("adryh").resolve("pistola.yml")));
    }
}
