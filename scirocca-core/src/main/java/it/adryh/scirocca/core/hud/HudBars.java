package it.adryh.scirocca.core.hud;

import it.adryh.scirocca.core.hud.HudCanvas.Run;
import it.adryh.scirocca.core.hud.HudCanvas.Tint;
import java.util.List;

/**
 * Le barre sopra la hotbar, con i caratteri del font {@code scirocca:hud_stats}: vita a
 * tutta larghezza, armatura e cibo a sinistra, colpi dell'arma a destra. La coordinata 0 è
 * il centro dello schermo. Codici e misure devono coincidere con {@code tools/hud.py}.
 */
final class HudBars {

    static final char HEALTH_FULL = '\uE300';
    static final char HEALTH_EMPTY = '\uE301';
    static final char ARMOR_FULL = '\uE302';
    static final char FOOD_FULL = '\uE305';
    static final char GUN = '\uE308';
    /** Estremi delle barre: poco meno della larghezza della hotbar. */
    private static final int LEFT = -90;
    private static final int RIGHT = 90;
    private static final int HEALTH_BLOCKS = 20;
    private static final int HEALTH_WIDTH = 9;
    private static final int SMALL_BLOCKS = 10;
    private static final int ARMOR_WIDTH = 7;
    private static final int FOOD_WIDTH = 7;
    private static final int BETWEEN = 4;
    private static final int GUN_WIDTH = 13;

    private HudBars() {
    }

    /**
     * @param health blocchi di vita pieni, da 0 a 20
     * @param armor punti armatura, da 0 a 20
     * @param food punti cibo, da 0 a 20
     * @param ammo colpi nel caricatore, oppure un numero negativo se non si impugna un'arma
     */
    static List<Run> compose(int health, int armor, int food, int ammo) {
        HudCanvas canvas = new HudCanvas();
        for (int i = 0; i < HEALTH_BLOCKS; i++) {
            canvas.moveTo(LEFT + i * HEALTH_WIDTH);
            canvas.glyph(i < health ? HEALTH_FULL : HEALTH_EMPTY, HEALTH_WIDTH);
        }
        // Armatura e cibo affiancati e centrati sotto il riquadro della regione.
        int smallLeft = -(SMALL_BLOCKS * (ARMOR_WIDTH + FOOD_WIDTH) + BETWEEN) / 2;
        halves(canvas, smallLeft, ARMOR_FULL, ARMOR_WIDTH, armor);
        halves(canvas, smallLeft + SMALL_BLOCKS * ARMOR_WIDTH + BETWEEN, FOOD_FULL, FOOD_WIDTH, food);
        if (ammo >= 0) {
            String count = Integer.toString(Math.min(ammo, 9999));
            canvas.moveTo(RIGHT - GUN_WIDTH - 3 - (HudCanvas.advanceOf(count) - 1));
            canvas.write(count);
            canvas.moveTo(RIGHT - GUN_WIDTH);
            canvas.glyph(GUN, GUN_WIDTH + 1);
        }
        return canvas.finish();
    }

    /** Dieci blocchi da due punti l'uno: pieno, mezzo o vuoto (tre caratteri consecutivi). */
    private static void halves(HudCanvas canvas, int left, char full, int width, int points) {
        for (int i = 0; i < SMALL_BLOCKS; i++) {
            int state = points >= 2 * i + 2 ? 0 : points == 2 * i + 1 ? 1 : 2;
            canvas.moveTo(left + i * width);
            canvas.use(Tint.WHITE);
            canvas.glyph((char) (full + state), width);
        }
    }

    /** Quanti blocchi di vita mostrare: almeno uno finché si è vivi. */
    static int healthBlocks(double health, double max) {
        if (health <= 0 || max <= 0) {
            return 0;
        }
        return (int) Math.min(HEALTH_BLOCKS, Math.ceil(health / max * HEALTH_BLOCKS));
    }
}
