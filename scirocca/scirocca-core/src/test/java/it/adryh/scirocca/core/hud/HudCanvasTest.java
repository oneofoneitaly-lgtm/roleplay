package it.adryh.scirocca.core.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.adryh.scirocca.core.hud.HudCanvas.Icon;
import it.adryh.scirocca.core.hud.HudCanvas.Run;
import it.adryh.scirocca.core.hud.HudCanvas.Text;
import it.adryh.scirocca.core.hud.HudCanvas.Tint;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class HudCanvasTest {

    /** Le righe tornano al punto di partenza: solo così lo shader le allinea al bordo. */
    @Test
    void everyRowHasNoWidth() {
        for (String value : List.of("", "1", "101.295,00 €", "GIORNALISTA", "x".repeat(80))) {
            int total = 0;
            for (Run run : HudCanvas.row(Icon.BANK, List.of(new Text(value, Tint.WHITE)))) {
                for (char c : run.glyphs().toCharArray()) {
                    total += advance(c);
                }
            }
            assertEquals(0, total, value);
        }
    }

    @Test
    void cleansUnsupportedCharacters() {
        assertEquals("CITTA' 5 €", HudCanvas.clean("Citta' 5\u00A0€"));
        assertEquals("PERCHE?", HudCanvas.clean("Perch\u00E9\u2603"));
    }

    @Test
    void colorsAreSeparatedByTint() {
        List<Run> runs = HudCanvas.row(Icon.ONLINE,
                List.of(new Text("1", Tint.WHITE), new Text(" /20", Tint.GRAY)));
        assertTrue(runs.stream().anyMatch(run -> run.tint() == Tint.GRAY && run.glyphs().startsWith(" /20")));
        assertEquals(0xFEFD01, Tint.GRAY.marker());
    }

    /** Le larghezze scritte nel codice devono essere quelle dei disegni nella resource pack. */
    @Test
    void advancesMatchTheTextures() throws IOException {
        Path assets = Path.of("resource-pack/assets/scirocca");
        if (!Files.isDirectory(assets)) {
            assets = Path.of("../resource-pack/assets/scirocca");
        }
        BufferedImage sheet = ImageIO.read(assets.resolve("textures/hud/lettere.png").toFile());
        String font = Files.readString(assets.resolve("font/hud_0.json"), StandardCharsets.UTF_8);
        // Il primo provider a immagine del font è quello delle lettere.
        Matcher block = Pattern.compile("lettere\\.png\"[^\\[]*\"chars\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL)
                .matcher(font);
        assertTrue(block.find(), "provider delle lettere non trovato");
        List<String> rows = new ArrayList<>();
        Matcher string = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(block.group(1));
        while (string.find()) {
            rows.add(unescape(string.group(1)));
        }
        int checked = 0;
        for (int row = 0; row < rows.size(); row++) {
            for (int column = 0; column < rows.get(row).length(); column++) {
                char c = rows.get(row).charAt(column);
                if (c == 0) {
                    continue;
                }
                assertEquals(width(sheet, column * 5, row * 7) + 1, HudCanvas.advance(c), "carattere " + c);
                checked++;
            }
        }
        assertTrue(checked > 40, "controllati solo " + checked + " caratteri");
    }

    private static int width(BufferedImage sheet, int left, int top) {
        for (int x = 4; x >= 0; x--) {
            for (int y = 0; y < 7; y++) {
                if (sheet.getRGB(left + x, top + y) >>> 24 != 0) {
                    return x + 1;
                }
            }
        }
        return 0;
    }

    private static String unescape(String json) {
        Matcher matcher = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(json);
        return matcher.replaceAll(found ->
                Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(found.group(1), 16))));
    }

    /** L'avanzamento che il gioco dà a ogni carattere del font della HUD. */
    private static int advance(char c) {
        if (c >= '\uF000' && c <= '\uF008') {
            return -(1 << (c - '\uF000'));
        }
        if (c >= '\uF010' && c <= '\uF018') {
            return 1 << (c - '\uF010');
        }
        if (c == '\uE200' || c == '\uE201') {
            return 4;
        }
        if (c >= '\uE210' && c <= '\uE217') {
            return (1 << (c - '\uE210')) + 1;
        }
        if (c >= '\uE220' && c <= '\uE225') {
            return 12;
        }
        return HudCanvas.advance(c);
    }
}
