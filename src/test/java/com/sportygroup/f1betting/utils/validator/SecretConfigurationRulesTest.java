package com.sportygroup.f1betting.utils.validator;

import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests minimum and nonblank requirements for configured secrets. */
class SecretConfigurationRulesTest {
    /** An all-whitespace outcome credential is rejected even when long enough. */
    @Test
    void blankOutcomeCredentialIsRejected() throws Exception {
        java.lang.reflect.Method method;
        try {
            method = SecretConfigurationRules.class.getMethod("outcomeCredential", String.class);
        } catch (NoSuchMethodException missing) {
            method = null;
        }
        assertNotNull(method, "outcome credential configuration rule must be reusable");
        var target = method;
        var error = assertThrows(InvocationTargetException.class, () -> target.invoke(null, " ".repeat(32)));
        assertEquals("Outcome credential must contain at least 32 bytes", error.getCause().getMessage());
    }

    /** A quote signing secret below the minimum byte length is rejected. */
    @Test
    void shortQuoteSecretIsRejected() throws Exception {
        Class<?> rules;
        try {
            rules = Class.forName("com.sportygroup.f1betting.utils.validator.SecretConfigurationRules");
        } catch (ClassNotFoundException missing) {
            rules = null;
        }
        assertNotNull(rules, "secret configuration rules must be reusable");
        var method = rules.getMethod("quoteSigningKey", String.class);
        var error = assertThrows(InvocationTargetException.class, () -> method.invoke(null, "short"));
        assertEquals("Quote signing secret must contain at least 32 bytes", error.getCause().getMessage());
    }
}
