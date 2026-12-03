package it.adryh.scirocca.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class Sha1Test {

    @Test
    void matchesTheKnownDigest() {
        byte[] hash = Sha1.of("abc".getBytes(StandardCharsets.US_ASCII));
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", Sha1.hex(hash));
    }
}
