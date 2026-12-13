package com.sportygroup.f1betting.utils.validator;

import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests reusable verification of signed quote tokens. */
class QuoteTokenVerifierTest {
    /** A missing quote token is rejected before signature processing. */
    @Test
    void missingTokenIsRejectedByReusableVerification() throws Exception {
        Class<?> type;
        try {
            type = Class.forName("com.sportygroup.f1betting.utils.validator.QuoteTokenVerifier");
        } catch (ClassNotFoundException missing) {
            type = null;
        }
        assertNotNull(type, "quote token verification must be reusable");
        var method = type.getMethod("verify", String.class, Function.class, QuoteClaimRules.class);
        Function<byte[], byte[]> sign = bytes -> bytes;
        var error = assertThrows(InvocationTargetException.class,
                () -> method.invoke(null, null, sign, QuoteClaimRules.standalone()));
        assertEquals("Invalid odds quote", error.getCause().getMessage());
    }
}
