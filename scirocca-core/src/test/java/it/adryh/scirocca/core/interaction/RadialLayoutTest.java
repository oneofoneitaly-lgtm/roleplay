package it.adryh.scirocca.core.interaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RadialLayoutTest {

    @Test
    void returnsOneOffsetPerButton() {
        for (int count = 0; count <= 7; count++) {
            assertEquals(count, RadialLayout.ring(count, 1.0, 0.6).size());
        }
    }

    @Test
    void fewButtonsSitBelowTheCard() {
        for (RadialLayout.Offset offset : RadialLayout.ring(2, 1.0, 0.6)) {
            assertEquals(-0.6, offset.up(), 1e-9);
        }
    }

    @Test
    void ringStartsAtTheTopAndGoesClockwise() {
        List<RadialLayout.Offset> ring = RadialLayout.ring(4, 1.0, 0.6);
        assertEquals(0.6, ring.get(0).up(), 1e-9);
        assertEquals(1.0, ring.get(1).right(), 1e-9);
        assertEquals(-0.6, ring.get(2).up(), 1e-9);
        assertEquals(-1.0, ring.get(3).right(), 1e-9);
    }

    @Test
    void buttonsDoNotCollide() {
        List<RadialLayout.Offset> ring = RadialLayout.ring(7, 0.95, 0.55);
        for (int i = 0; i < ring.size(); i++) {
            for (int j = i + 1; j < ring.size(); j++) {
                double dx = Math.abs(ring.get(i).right() - ring.get(j).right());
                double dy = Math.abs(ring.get(i).up() - ring.get(j).up());
                assertTrue(dx > 0.3 || dy > 0.16, "pulsanti " + i + " e " + j + " sovrapposti");
            }
        }
    }
}
