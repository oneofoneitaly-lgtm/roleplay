package it.adryh.scirocca.core.gang;

/**
 * I riquadri dei menu: riga, colonna, larghezza e altezza in caselle. Le stesse posizioni sono
 * disegnate negli sfondi da tools/pack.py.
 */
enum GangLayout {
    ;

    record Tile(int column, int row, int width, int height) {

        /** La casella al centro della prima riga del riquadro. */
        int centerSlot() {
            return row * 9 + column + (width - 1) / 2;
        }
    }

    // principale
    static final Tile MEMBERS = new Tile(0, 1, 3, 2);
    static final Tile HIRE = new Tile(3, 1, 3, 2);
    static final Tile TREASURY = new Tile(6, 1, 3, 2);
    static final Tile ARMORY = new Tile(0, 3, 3, 2);
    static final Tile KIT = new Tile(3, 3, 3, 2);
    static final Tile RANKING = new Tile(6, 3, 3, 2);
    static final Tile QUIT = new Tile(3, 5, 3, 1);

    // fonda
    static final Tile FOUND = new Tile(2, 1, 5, 2);
    static final Tile ACCEPT = new Tile(0, 4, 3, 2);
    static final Tile VISITOR_RANKING = new Tile(3, 4, 3, 2);
    static final Tile DECLINE = new Tile(6, 4, 3, 2);

    // membro
    static final Tile PROMOTE = new Tile(0, 2, 3, 2);
    static final Tile DEMOTE = new Tile(3, 2, 3, 2);
    static final Tile FIRE = new Tile(6, 2, 3, 2);
    static final Tile HAND_OVER = new Tile(2, 4, 5, 1);

    // cassa
    static final Tile DEPOSIT_SMALL = new Tile(0, 1, 2, 2);
    static final Tile DEPOSIT_MEDIUM = new Tile(2, 1, 2, 2);
    static final Tile DEPOSIT_LARGE = new Tile(5, 1, 2, 2);
    static final Tile DEPOSIT_OTHER = new Tile(7, 1, 2, 2);
    static final Tile WITHDRAW_SMALL = new Tile(0, 3, 2, 2);
    static final Tile WITHDRAW_MEDIUM = new Tile(2, 3, 2, 2);
    static final Tile WITHDRAW_LARGE = new Tile(5, 3, 2, 2);
    static final Tile WITHDRAW_OTHER = new Tile(7, 3, 2, 2);

    // conferma
    static final Tile CONFIRM = new Tile(0, 3, 4, 2);
    static final Tile CANCEL = new Tile(5, 3, 4, 2);

    // kit
    static final Tile CLAIM = new Tile(2, 3, 5, 2);

    // barra in basso
    static final Tile BACK = new Tile(0, 5, 3, 1);

    /** Casella dell'oggetto informativo in alto, al centro. */
    static final int HEADER_SLOT = 4;
    /** Casella dell'oggetto al centro della seconda riga. */
    static final int SUBJECT_SLOT = 13;
    /** Elenchi: dalla seconda alla quinta riga. */
    static final int LIST_START = 9;
    static final int LIST_SIZE = 36;
    static final int PREVIOUS_SLOT = 48;
    static final int NEXT_SLOT = 50;
}
