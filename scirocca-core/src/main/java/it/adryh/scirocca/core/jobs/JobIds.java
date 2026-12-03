package it.adryh.scirocca.core.jobs;

import java.util.Locale;

/** Nomi dei lavori, compresi quelli delle versioni precedenti. */
public final class JobIds {

    /** Il vecchio lavoro "polizia", ancora usato per chiamare tutte le forze dell'ordine. */
    public static final String LAW = "polizia";
    public static final String LSPD = "guardia_reale";

    private JobIds() {
    }

    /** Chi nel database era "polizia" ora è una Guardia Reale. */
    public static String normalize(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.equals(LAW) ? LSPD : lower;
    }
}
