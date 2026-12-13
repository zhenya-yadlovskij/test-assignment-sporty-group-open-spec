package com.sportygroup.f1betting.utils.validator;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests reusable validation of provider configuration. */
class ProviderSettingsRulesTest {
    /** A blank namespace is rejected by the shared namespace rule. */
    @Test
    void blankProviderNamespaceIsRejectedByReusableRule() throws Exception {
        java.lang.reflect.Method method;
        try {
            method = ProviderSettingsRules.class.getMethod("requireNamespace", String.class);
        } catch (NoSuchMethodException missing) {
            method = null;
        }
        assertNotNull(method, "provider namespace rule must be reusable");
        var target = method;
        var error = assertThrows(InvocationTargetException.class, () -> target.invoke(null, " "));
        assertEquals("Provider namespace must not be blank", error.getCause().getMessage());
    }

    /** A zero request budget is rejected by the provider settings rule. */
    @Test
    void zeroRequestLimitIsRejectedByReusableRule() throws Exception {
        Class<?> rules;
        try {
            rules = Class.forName("com.sportygroup.f1betting.utils.validator.ProviderSettingsRules");
        } catch (ClassNotFoundException missing) {
            rules = null;
        }
        assertNotNull(rules, "provider settings rules must be reusable");
        var method = rules.getMethod("validate", URI.class, int.class, Duration.class, Duration.class);
        var error = assertThrows(InvocationTargetException.class,
                () -> method.invoke(null, URI.create("https://example.com"), 0, Duration.ofMinutes(1), Duration.ofSeconds(1)));
        assertEquals("OpenF1 provider settings must be positive and complete", error.getCause().getMessage());
    }
}
