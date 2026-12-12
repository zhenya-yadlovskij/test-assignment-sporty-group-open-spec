package com.sportygroup.f1betting.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EurAmountTest {
    @Test
    void convertsDecimalEurosToExactCents() {
        assertEquals(1250, EurAmount.toCents("12.50"));
        assertEquals(1250, EurAmount.toCents("12.5"));
        assertEquals(1, EurAmount.toCents("0.01"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "0.001", "1.001", "1e2", "abc", ""})
    void rejectsNonPositiveSubCentAndMalformedAmounts(String amount) {
        assertThrows(IllegalArgumentException.class, () -> EurAmount.toCents(amount));
    }

    @Test
    void rejectsAmountsThatOverflowCents() {
        assertThrows(IllegalArgumentException.class, () -> EurAmount.toCents("92233720368547758.08"));
    }

    @Test
    void formatsCentsAsExactlyTwoDecimalPlaces() {
        assertEquals("87.50", EurAmount.formatCents(8_750));
        assertEquals("0.00", EurAmount.formatCents(0));
    }
}
