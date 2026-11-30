package it.adryh.scirocca.core.gang;

import java.util.regex.Pattern;

/** Gradi e permessi, senza dipendenze dal server. */
public final class GangRules {

    public static final int MEMBER = 0;
    public static final int DEPUTY = 1;
    public static final int LEADER = 2;

    /** Parole di lettere, numeri e trattini bassi separate da un solo spazio. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+( [A-Za-z0-9_]+)*");
    private static final Pattern TAG = Pattern.compile("[A-Z0-9]{2,5}");

    private GangRules() {
    }

    public static boolean validName(String name) {
        return name.length() >= 3 && name.length() <= 16 && NAME.matcher(name).matches();
    }

    public static boolean validTag(String tag) {
        return TAG.matcher(tag).matches();
    }

    /** Assumere, licenziare e comprare armi: dal vice in su. */
    public static boolean canManage(int rank) {
        return rank >= DEPUTY;
    }

    /** Si espelle solo chi ha un grado inferiore al proprio. */
    public static boolean canKick(int actor, int target) {
        return canManage(actor) && actor > target;
    }

    /** Gradi, comando, prelievi e scioglimento: solo il capo. */
    public static boolean isBoss(int rank) {
        return rank == LEADER;
    }

    public static String rankName(int rank) {
        return switch (rank) {
            case LEADER -> "Capo";
            case DEPUTY -> "Vice";
            default -> "Membro";
        };
    }
}
