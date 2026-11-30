package it.adryh.scirocca.core.gang;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GangRulesTest {

    @Test
    void acceptsOnlySimpleNamesAndTags() {
        assertTrue(GangRules.validName("Vento_Rosso"));
        assertFalse(GangRules.validName("ab"));
        assertFalse(GangRules.validName("nome con spazi"));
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
    void kicksOnlyLowerRanks() {
        assertTrue(GangRules.canKick(GangRules.LEADER, GangRules.DEPUTY));
        assertTrue(GangRules.canKick(GangRules.DEPUTY, GangRules.MEMBER));
        assertFalse(GangRules.canKick(GangRules.DEPUTY, GangRules.DEPUTY));
        assertFalse(GangRules.canKick(GangRules.DEPUTY, GangRules.LEADER));
        assertFalse(GangRules.canKick(GangRules.MEMBER, GangRules.MEMBER));
    }
}
