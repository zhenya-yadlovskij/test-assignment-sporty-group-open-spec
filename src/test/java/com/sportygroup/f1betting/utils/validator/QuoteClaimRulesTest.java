package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Tests validation of authenticated quote claim representations. */
class QuoteClaimRulesTest {
    /** An equivalent but noncanonical expiry string is rejected. */
    @Test
    void nonCanonicalExpiryIsRejected() throws Exception {
        java.lang.reflect.Method method;
        try {
            method = QuoteClaimRules.class.getMethod("valid", OddsQuoteSigner.Claims.class, String.class);
        } catch (NoSuchMethodException missing) {
            method = null;
        }
        assertNotNull(method, "canonical claim rule must be reusable");
        var claims = new OddsQuoteSigner.Claims(UUID.randomUUID(), 44, 2, Instant.parse("2025-01-01T00:00:00Z"));
        assertFalse((boolean) method.invoke(QuoteClaimRules.standalone(), claims, "2025-01-01T00:00:00.000Z"));
    }
}
