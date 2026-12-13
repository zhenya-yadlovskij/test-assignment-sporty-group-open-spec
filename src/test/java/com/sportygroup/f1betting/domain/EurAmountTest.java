package com.sportygroup.f1betting.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Exercises exact EUR amount conversion, validation and formatting. */
class EurAmountTest {
    /** Decimal EUR values are converted to integral cents without rounding. */
    @Test
    void convertsDecimalEurosToExactCents() {
        assertEquals(1250, EurAmount.toCents("12.50"));
        assertEquals(1250, EurAmount.toCents("12.5"));
        assertEquals(1, EurAmount.toCents("0.01"));
    }

    /** Rejects zero, negative, sub-cent and malformed inputs. */
    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "0.001", "1.001", "1e2", "abc", ""})
    void rejectsNonPositiveSubCentAndMalformedAmounts(String amount) {
        assertThrows(IllegalArgumentException.class, () -> EurAmount.toCents(amount));
    }

    /** Rejects valid-looking values that overflow the cent representation. */
    @Test
    void rejectsAmountsThatOverflowCents() {
        assertThrows(IllegalArgumentException.class, () -> EurAmount.toCents("92233720368547758.08"));
    }

    /** Formats cent balances with two fractional digits, including zero. */
    @Test
    void formatsCentsAsExactlyTwoDecimalPlaces() {
        assertEquals("87.50", EurAmount.formatCents(8_750));
        assertEquals("0.00", EurAmount.formatCents(0));
    }
}
