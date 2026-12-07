package it.adryh.scirocca.core.hud;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compone le righe della HUD con i caratteri dei font {@code scirocca:hud_0..4}.
 *
 * <p>La coordinata orizzontale 0 è il bordo destro dello schermo: ci pensa lo shader della
 * resource pack. Ogni riga parte da 0, disegna e torna a 0, così il testo intero è largo
 * zero. Codici e larghezze devono coincidere con {@code tools/hud.py}.
 */
final class HudCanvas {

    /** Distanza dal bordo destro. */
    static final int MARGIN = 4;
    /** Larghezza massima delle scritte di una riga: il resto viene tagliato. */
    static final int MAX_TEXT = 150;

    private static final char CAP_LEFT = '';
    private static final char CAP_RIGHT = '';
    private static final char FILL = '';
    private static final int FILL_COUNT = 8;
    private static final char TILE = '';
    private static final char SPACE_BACK = '';
    private static final char SPACE_FORWARD = '';
    private static final int LARGEST_SPACE = 8;
    private static final int CAP_WIDTH = 3;
    private static final int TILE_WIDTH = 11;
    /** Distacco tra l'icona e le scritte. */
    private static final int GAP = 5;
    /** Spazio tra gli estremi oltre alle scritte: icona, distacco e margine. */
    private static final int PADDING = 19;
    /** Come {@code PADDING}, per i riquadri senza icona. */
    private static final int PADDING_PLAIN = 8;

    private static final String SUPPORTED =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,:!'-+/()?_&#€ ";
    /** Avanzamento dei caratteri diversi da 6 (larghezza del disegno più uno). */
    private static final Map<Character, Integer> ADVANCES = Map.of(
            'I', 4, '.', 2, ',', 3, ':', 2, '!', 2, '\'', 2, '-', 4, '(', 3, ')', 3, ' ', 4);

    /** L'ordine è quello di {@code ICONS} in tools/hud.py. */
    enum Icon { BANK, JOB, DUTY, CLAN, ONLINE, CLOCK, PIN, GUIDE, ARROW_0, ARROW_1, ARROW_2, ARROW_3, ARROW_4,
        ARROW_5, ARROW_6, ARROW_7, PRISON, HOME, MOUNT, COIN, GOAL;

        /** La freccia che indica il settore (0 = avanti, poi in senso orario ogni 45 gradi). */
        static Icon arrow(int sector) {
            return values()[ARROW_0.ordinal() + Math.floorMod(sector, 8)];
        }
    }

    /** Colore di una scritta: la posizione è quella di {@code TINTS} in tools/hud.py. */
    enum Tint { WHITE, GRAY, GREEN, ROSSO, ARANCIO, GIALLO, VERDE, AZZURRO, VIOLA, BIANCO, NERO;

        /** Il colore riservato per la HUD ancorata in alto a destra. */
        int marker() {
            return 0xFEFD00 + ordinal();
        }

        /** Il colore riservato per l'orologio, al centro dello schermo in alto. */
        int centerMarker() {
            return 0xFEFB00 + ordinal();
        }

        /** Il colore riservato per le barre ancorate in basso al centro. */
        int bottomMarker() {
            return 0xFEFC00 + ordinal();
        }
    }

    record Text(String value, Tint tint) {
    }

    /** Caratteri consecutivi con lo stesso colore. */
    record Run(String glyphs, Tint tint) {
    }

    private final List<Run> runs = new ArrayList<>();
    private final StringBuilder current = new StringBuilder();
    private Tint tint = Tint.WHITE;
    private int cursor;

    HudCanvas() {
    }

    /** Larghezza delle scritte di una riga, in pixel. */
    static int width(List<Text> texts) {
        return Math.max(0, fit(texts).stream().mapToInt(text -> advanceOf(text.value())).sum() - 1);
    }

    /** Un riquadro con la sua icona (se {@code null}, solo scritte): un pezzo della riga in alto. */
    record Pill(Icon icon, List<Text> texts) {
    }

    /** Spazio tra due riquadri affiancati. */
    static final int BETWEEN_PILLS = 3;

    /** Larghezza totale di un riquadro, estremi compresi. */
    static int pillWidth(Icon icon, List<Text> texts, int width) {
        return 2 * CAP_WIDTH + middle(icon, fit(texts), width);
    }

    private static int middle(Icon icon, List<Text> fitted, int width) {
        return Math.min(MAX_TEXT, Math.max(width, width(fitted))) + (icon == null ? PADDING_PLAIN : PADDING);
    }

    /**
     * Una riga: icona a sinistra e scritte, in un riquadro scuro. Con la stessa {@code width}
     * per tutte le righe i riquadri risultano uguali e le icone incolonnate. Ancorata a destra.
     */
    static List<Run> row(Icon icon, List<Text> texts, int width) {
        return at(icon, texts, width, -(MARGIN + pillWidth(icon, texts, width)));
    }

    /** Un riquadro centrato sullo schermo. */
    static List<Run> centered(Icon icon, List<Text> texts) {
        return at(icon, texts, 0, -(pillWidth(icon, texts, 0) / 2));
    }

    /** Più riquadri affiancati, centrati insieme sullo schermo. */
    static List<Run> group(List<Pill> pills) {
        int total = BETWEEN_PILLS * (pills.size() - 1);
        for (Pill pill : pills) {
            total += pillWidth(pill.icon(), pill.texts(), 0);
        }
        List<Run> runs = new ArrayList<>();
        int left = -(total / 2);
        for (Pill pill : pills) {
            runs.addAll(at(pill.icon(), pill.texts(), 0, left));
            left += pillWidth(pill.icon(), pill.texts(), 0) + BETWEEN_PILLS;
        }
        return runs;
    }

    /** Un riquadro senza icona: il bordo sinistro sta a {@code left} dal punto di ancoraggio. */
    static List<Run> at(Icon icon, List<Text> texts, int width, int left) {
        List<Text> fitted = fit(texts);
        int middle = middle(icon, fitted, width);
        HudCanvas canvas = new HudCanvas();

        canvas.moveTo(left);
        canvas.glyph(CAP_LEFT, CAP_WIDTH + 1);
        canvas.moveTo(canvas.cursor - 1);
        int remaining = middle;
        for (int power = FILL_COUNT - 1; power >= 0; power--) {
            while (remaining >= 1 << power) {
                canvas.glyph((char) (FILL + power), (1 << power) + 1);
                // Il gioco lascia un pixel dopo ogni carattere: i pezzi vanno accostati.
                canvas.moveTo(canvas.cursor - 1);
                remaining -= 1 << power;
            }
        }
        canvas.glyph(CAP_RIGHT, CAP_WIDTH + 1);

        canvas.moveTo(left + CAP_WIDTH);
        if (icon != null) {
            canvas.glyph((char) (TILE + icon.ordinal()), TILE_WIDTH + 1);
            canvas.moveTo(left + CAP_WIDTH + TILE_WIDTH + GAP);
        } else {
            canvas.moveTo(left + CAP_WIDTH + PADDING_PLAIN / 2);
        }
        for (Text text : fitted) {
            canvas.use(text.tint());
            canvas.write(text.value());
        }
        canvas.use(Tint.WHITE);
        return canvas.finish();
    }

    void write(String text) {
        text.chars().forEach(c -> glyph((char) c, advance((char) c)));
    }

    /** Torna al punto di partenza e restituisce quanto disegnato. */
    List<Run> finish() {
        moveTo(0);
        flush();
        return List.copyOf(runs);
    }

    /** Maiuscole senza accenti; i caratteri che il font non ha diventano punti di domanda. */
    static String clean(String value) {
        String plain = Normalizer.normalize(value.replace(' ', ' '), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ITALY);
        StringBuilder result = new StringBuilder();
        plain.codePoints().forEach(c -> result.append(SUPPORTED.indexOf(c) >= 0 ? (char) c : '?'));
        return result.toString();
    }

    static int advance(char c) {
        return ADVANCES.getOrDefault(c, 6);
    }

    static int advanceOf(String text) {
        return text.chars().map(c -> advance((char) c)).sum();
    }

    private static List<Text> fit(List<Text> texts) {
        List<Text> result = new ArrayList<>();
        int room = MAX_TEXT;
        for (Text text : texts) {
            String value = clean(text.value());
            int length = 0;
            while (length < value.length() && advance(value.charAt(length)) <= room) {
                room -= advance(value.charAt(length));
                length++;
            }
            result.add(new Text(value.substring(0, length), text.tint()));
            if (length < value.length()) {
                break;
            }
        }
        return result;
    }

    void use(Tint next) {
        if (next != tint) {
            flush();
            tint = next;
        }
    }

    private void flush() {
        if (!current.isEmpty()) {
            runs.add(new Run(current.toString(), tint));
            current.setLength(0);
        }
    }

    void glyph(char c, int advance) {
        current.append(c);
        cursor += advance;
    }

    /** Sposta il cursore con i caratteri vuoti, larghi potenze di due. */
    void moveTo(int target) {
        int distance = Math.abs(target - cursor);
        char base = target < cursor ? SPACE_BACK : SPACE_FORWARD;
        for (int power = LARGEST_SPACE; power >= 0; power--) {
            while (distance >= 1 << power) {
                current.append((char) (base + power));
                distance -= 1 << power;
            }
        }
        cursor = target;
    }
}
