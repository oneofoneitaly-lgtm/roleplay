package it.adryh.scirocca.core.bank;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CardNumberTest {

    @Test
    void derivesReadableNumberFromTheCardId() {
        UUID id = UUID.fromString("0a1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");
        assertEquals("SC-0A1B-2C3D", CardNumber.of(id));
    }
}
