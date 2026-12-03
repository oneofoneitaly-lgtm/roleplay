package it.adryh.scirocca.api.bank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void parsesCommonInputs() {
        assertEquals(1000, Money.parse("10").getAsLong());
        assertEquals(1050, Money.parse("10,5").getAsLong());
        assertEquals(1005, Money.parse("10.05").getAsLong());
        assertEquals(0, Money.parse("0").getAsLong());
    }

    @Test
    void rejectsDangerousInputs() {
        assertFalse(Money.parse("-5").isPresent());
        assertFalse(Money.parse("1.000").isPresent());
        assertFalse(Money.parse("1e9").isPresent());
        assertFalse(Money.parse("NaN").isPresent());
        assertFalse(Money.parse("").isPresent());
        assertFalse(Money.parse(null).isPresent());
        assertFalse(Money.parse("9999999999999").isPresent());
    }

    @Test
    void formatsInItalianStyle() {
        assertEquals("0,05 €", Money.format(5));
        assertEquals("250,00 €", Money.format(25_000));
        assertEquals("1.234.567,89 €", Money.format(123_456_789));
        assertEquals("-12,30 €", Money.format(-1230));
    }
}
