package it.adryh.scirocca.core.gang;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GangRulesTest {

    @Test
    void acceptsOnlySimpleNamesAndTags() {
        assertTrue(GangRules.validName("Vento_Rosso"));
        assertFalse(GangRules.validName("ab"));
        assertTrue(GangRules.validName("Vento Rosso"));
        assertFalse(GangRules.validName("doppio  spazio"));
        assertFalse(GangRules.validName(" Spazio"));
        assertFalse(GangRules.validName("un nome troppo lungo"));
        assertFalse(GangRules.validName("<red>furbo"));
        assertTrue(GangRules.validTag("VR9"));
        assertFalse(GangRules.validTag("vr"));
        assertFalse(GangRules.validTag("TROPPO"));
    }

    @Test
    void onlyDeputyAndAboveCanManage() {
        assertFalse(GangRules.canManage(GangRules.MEMBER));
        assertTrue(GangRules.canManage(GangRules.DEPUTY));
        assertTrue(GangRules.canManage(GangRules.LEADER));
    }

    @Test
    void onlyTheLeaderIsBoss() {
        assertTrue(GangRules.isBoss(GangRules.LEADER));
        assertFalse(GangRules.isBoss(GangRules.DEPUTY));
    }

    @Test
    void fallsBackToADefaultColor() {
        assertTrue(GangColor.fromHex("#3ecf6b") == GangColor.VERDE);
        assertTrue(GangColor.fromHex("boh") == GangColor.ARANCIO);
    }

    @Test
    void kicksOnlyLowerRanks() {
        assertTrue(GangRules.canKick(GangRules.LEADER, GangRules.DEPUTY));
        assertTrue(GangRules.canKick(GangRules.DEPUTY, GangRules.MEMBER));
        assertFalse(GangRules.canKick(GangRules.DEPUTY, GangRules.DEPUTY));
        assertFalse(GangRules.canKick(GangRules.DEPUTY, GangRules.LEADER));
        assertFalse(GangRules.canKick(GangRules.MEMBER, GangRules.MEMBER));
    }
}
