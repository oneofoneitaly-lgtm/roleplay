package it.adryh.scirocca.economy;

/**
 * Domanda e offerta in forma pura. Il prezzo è {@code base * moltiplicatore}:
 * ogni unità venduta abbassa il moltiplicatore, il tempo lo riporta verso 1.
 */
final class PriceCurve {

    record Quote(long totalCents, double multiplierAfter) {
    }

    private PriceCurve() {
    }

    static long unitPrice(long baseCents, double multiplier) {
        return Math.round(baseCents * multiplier);
    }

    /**
     * Ogni unità è pagata al prezzo del momento, quindi vendere in blocco o un pezzo
     * alla volta dà lo stesso incasso (a meno degli arrotondamenti).
     */
    static Quote sell(long baseCents, double multiplier, int units, double elasticity, double floor) {
        double current = multiplier;
        double total = 0;
        double step = Math.exp(-elasticity);
        for (int i = 0; i < units; i++) {
            total += baseCents * current;
            current = Math.max(floor, current * step);
        }
        return new Quote(Math.round(total), current);
    }

    /** Recupera una frazione {@code rate} della distanza dal prezzo base. */
    static double recover(double multiplier, double rate) {
        return multiplier + (1 - multiplier) * rate;
    }
}
