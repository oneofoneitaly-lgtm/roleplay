package it.adryh.scirocca.core.interaction;

import java.util.ArrayList;
import java.util.List;

/** Geometria pura del menu: coordinate (destra, alto) rispetto al centro della scheda. */
final class RadialLayout {

    record Offset(double right, double up) {
    }

    private static final double PAIR_SPREAD = 0.45;

    private RadialLayout() {
    }

    /**
     * Uno o due pulsanti stanno sotto la scheda; da tre in su formano un'ellisse
     * che parte dall'alto e procede in senso orario.
     */
    static List<Offset> ring(int count, double radiusX, double radiusY) {
        if (count <= 0) {
            return List.of();
        }
        if (count == 1) {
            return List.of(new Offset(0, -radiusY));
        }
        if (count == 2) {
            return List.of(new Offset(-PAIR_SPREAD, -radiusY), new Offset(PAIR_SPREAD, -radiusY));
        }
        List<Offset> offsets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI / 2 - 2 * Math.PI * i / count;
            offsets.add(new Offset(radiusX * Math.cos(angle), radiusY * Math.sin(angle)));
        }
        return offsets;
    }
}
