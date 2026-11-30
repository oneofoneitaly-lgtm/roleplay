package it.adryh.scirocca.api.bank;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Il denaro è sempre un {@code long} in centesimi: mai {@code double} per i saldi. */
public final class Money {

    private static final Pattern INPUT = Pattern.compile("^(\\d{1,12})(?:[.,](\\d{1,2}))?$");

    private Money() {
    }

    /** Accetta "10", "10,5", "10.50". Rifiuta segni, separatori delle migliaia e più di 2 decimali. */
    public static OptionalLong parse(String text) {
        if (text == null) {
            return OptionalLong.empty();
        }
        Matcher matcher = INPUT.matcher(text.trim());
        if (!matcher.matches()) {
            return OptionalLong.empty();
        }
        long euros = Long.parseLong(matcher.group(1));
        String decimals = matcher.group(2);
        long cents = 0;
        if (decimals != null) {
            cents = Long.parseLong(decimals.length() == 1 ? decimals + "0" : decimals);
        }
        return OptionalLong.of(euros * 100 + cents);
    }

    /** Formato italiano: {@code 1.234,56 €}. */
    public static String format(long cents) {
        String sign = cents < 0 ? "-" : "";
        long absolute = Math.abs(cents);
        String euros = Long.toString(absolute / 100);
        StringBuilder grouped = new StringBuilder();
        for (int i = 0; i < euros.length(); i++) {
            if (i > 0 && (euros.length() - i) % 3 == 0) {
                grouped.append('.');
            }
            grouped.append(euros.charAt(i));
        }
        long rest = absolute % 100;
        return sign + grouped + "," + (rest < 10 ? "0" : "") + rest + " €";
    }
}
