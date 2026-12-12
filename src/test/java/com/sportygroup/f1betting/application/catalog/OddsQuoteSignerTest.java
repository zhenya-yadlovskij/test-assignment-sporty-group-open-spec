package com.sportygroup.f1betting.application.catalog;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OddsQuoteSignerTest {
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    private static final UUID EVENT = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");

    @Test
    void verifiesAndReturnsTheAuthenticatedQuoteClaims() {
        var signer = new OddsQuoteSigner(SECRET);
        var expiry = Instant.parse("2025-01-01T00:15:00.123456789Z");

        var claims = signer.verify(signer.issue(EVENT, 44, 3, expiry));

        assertEquals(new OddsQuoteSigner.Claims(EVENT, 44, 3, expiry), claims);
    }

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

    @Test
    void rejectsMalformedQuoteTokens() {
        assertThrows(IllegalArgumentException.class, () -> new OddsQuoteSigner(SECRET).verify("not-a-quote"));
    }
}
