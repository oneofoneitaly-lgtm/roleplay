package it.adryh.scirocca.core.gang;

import java.util.regex.Pattern;

/** Gradi e permessi, senza dipendenze dal server. */
public final class GangRules {

    public static final int MEMBER = 0;
    public static final int DEPUTY = 1;
    public static final int LEADER = 2;

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern TAG = Pattern.compile("[A-Z0-9]{2,5}");

    private GangRules() {
    }

    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    public static boolean validTag(String tag) {
        return TAG.matcher(tag).matches();
    }

    /** Invitare e comprare armi: dal vice in su. */
    public static boolean canManage(int rank) {
        return rank >= DEPUTY;
    }

    /** Si espelle solo chi ha un grado inferiore al proprio. */
    public static boolean canKick(int actor, int target) {
        return canManage(actor) && actor > target;
    }

    public static String rankName(int rank) {
        return switch (rank) {
            case LEADER -> "Capo";
            case DEPUTY -> "Vice";
            default -> "Membro";
        };
    }
}
