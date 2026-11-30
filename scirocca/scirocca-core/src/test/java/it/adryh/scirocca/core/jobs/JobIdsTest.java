package it.adryh.scirocca.core.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JobIdsTest {

    @Test
    void oldPoliceJobBecomesLspd() {
        assertEquals("lspd", JobIds.normalize("polizia"));
        assertEquals("lspd", JobIds.normalize("POLIZIA"));
        assertEquals("sceriffo", JobIds.normalize("Sceriffo"));
    }
}
