package it.adryh.scirocca.api.text;

/**
 * Il maiuscoletto di Scirocca: ᴘʀᴏᴠᴀ ꜰᴏɴᴛ. Sono caratteri Unicode che il gioco sa già
 * disegnare; cifre, simboli e lettere accentate restano come sono.
 */
public final class SmallCaps {

    /** Da A a Z. La X non ha un maiuscoletto proprio. */
    private static final String LETTERS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private SmallCaps() {
    }

    public static String of(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'a' && c <= 'z') {
                result.append(LETTERS.charAt(c - 'a'));
            } else if (c >= 'A' && c <= 'Z') {
                result.append(LETTERS.charAt(c - 'A'));
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }
}
