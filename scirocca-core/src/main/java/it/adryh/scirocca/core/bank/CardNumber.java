package it.adryh.scirocca.core.bank;

import java.util.Locale;
import java.util.UUID;

/** Numero leggibile stampato sulla carta, derivato dal suo identificativo. */
public final class CardNumber {

    private CardNumber() {
    }

    public static String of(UUID cardId) {
        String hex = cardId.toString().replace("-", "").toUpperCase(Locale.ROOT);
        return "SC-" + hex.substring(0, 4) + "-" + hex.substring(4, 8);
    }
}
