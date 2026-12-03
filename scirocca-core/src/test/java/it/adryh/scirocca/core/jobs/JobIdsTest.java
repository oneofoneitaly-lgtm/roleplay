package it.adryh.scirocca.core.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JobIdsTest {

    @Test
    void oldPoliceJobBecomesRoyalGuard() {
        assertEquals("guardia_reale", JobIds.normalize("polizia"));
        assertEquals("guardia_reale", JobIds.normalize("POLIZIA"));
        assertEquals("capitano", JobIds.normalize("Capitano"));
    }
}
