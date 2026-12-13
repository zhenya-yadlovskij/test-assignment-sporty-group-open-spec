package com.sportygroup.f1betting.service.catalog;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Tests quote claim constraints and signed-token verification. */
class OddsQuoteSignerTest {
    /** Valid-length test signing secret. */
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    /** Public event identifier bound to test quotes. */
    private static final UUID EVENT = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");

    /** Odds above four violate quote claim constraints. */
    @Test
    void quoteClaimsRequireOddsAtMostFour() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(OddsQuoteSigner.Claims.class, "odds", 5).isEmpty());
        }
    }

    /** Odds below two violate quote claim constraints. */
    @Test
    void quoteClaimsRequireOddsAtLeastTwo() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(OddsQuoteSigner.Claims.class, "odds", 1).isEmpty());
        }
    }

    /** A zero driver number violates quote claim constraints. */
    @Test
    void quoteClaimsRequirePositiveDriver() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(OddsQuoteSigner.Claims.class, "driverNumber", 0).isEmpty());
        }
    }

    /** A signed quote round-trips its authenticated claims, including nanosecond expiry. */
    @Test
    void verifiesAndReturnsTheAuthenticatedQuoteClaims() {
        var signer = new OddsQuoteSigner(SECRET);
        var expiry = Instant.parse("2025-01-01T00:15:00.123456789Z");

        var claims = signer.verify(signer.issue(EVENT, 44, 3, expiry));

        assertEquals(new OddsQuoteSigner.Claims(EVENT, 44, 3, expiry), claims);
    }

    /** A tampered signature is rejected. */
    @Test
    void rejectsAnInvalidSignature() {
        var signer = new OddsQuoteSigner(SECRET);
        var valid = signer.issue(EVENT, 44, 3, Instant.parse("2025-01-01T00:15:00Z"));
        int signatureStart = valid.indexOf('.') + 1;
        var tampered = valid.substring(0, signatureStart)
                + (valid.charAt(signatureStart) == 'A' ? "B" : "A")
                + valid.substring(signatureStart + 1);

        assertThrows(IllegalArgumentException.class, () -> signer.verify(tampered));
    }

    /** A token without the expected structure is rejected. */
    @Test
    void rejectsMalformedQuoteTokens() {
        assertThrows(IllegalArgumentException.class, () -> new OddsQuoteSigner(SECRET).verify("not-a-quote"));
    }
}
