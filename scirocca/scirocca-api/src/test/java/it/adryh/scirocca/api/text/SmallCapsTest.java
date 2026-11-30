package it.adryh.scirocca.api.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SmallCapsTest {

    @Test
    void convertsBothCases() {
        assertEquals("ᴘʀᴏᴠᴀ ꜰᴏɴᴛ ᴇꜱᴇᴍᴘɪᴏ", SmallCaps.of("Prova FONT esempio"));
    }

    @Test
    void leavesDigitsSymbolsAndAccentsAlone() {
        assertEquals("1.250,00 € /ɢᴀɴɢ ᴘᴇʀᴄʜé", SmallCaps.of("1.250,00 € /gang perché"));
    }
}
