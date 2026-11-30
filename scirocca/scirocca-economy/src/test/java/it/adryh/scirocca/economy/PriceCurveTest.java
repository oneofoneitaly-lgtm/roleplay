package it.adryh.scirocca.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PriceCurveTest {

    @Test
    void sellingLowersThePrice() {
        PriceCurve.Quote quote = PriceCurve.sell(100, 1.0, 64, 0.01, 0.2);
        assertTrue(quote.multiplierAfter() < 1.0);
        assertTrue(quote.totalCents() < 6400);
        assertTrue(quote.totalCents() > 0);
    }

    @Test
    void splittingASaleDoesNotPayMore() {
        PriceCurve.Quote whole = PriceCurve.sell(800, 1.0, 64, 0.005, 0.2);
        PriceCurve.Quote first = PriceCurve.sell(800, 1.0, 32, 0.005, 0.2);
        PriceCurve.Quote second = PriceCurve.sell(800, first.multiplierAfter(), 32, 0.005, 0.2);
        assertTrue(Math.abs(whole.totalCents() - first.totalCents() - second.totalCents()) <= 1);
    }

    @Test
    void priceNeverFallsBelowTheFloor() {
        PriceCurve.Quote quote = PriceCurve.sell(100, 1.0, 2000, 0.05, 0.2);
        assertEquals(0.2, quote.multiplierAfter(), 1e-9);
    }

    @Test
    void marketRecoversTowardsTheBasePrice() {
        assertEquals(0.575, PriceCurve.recover(0.5, 0.15), 1e-9);
        assertEquals(1.0, PriceCurve.recover(1.0, 0.15), 1e-9);
    }
}
