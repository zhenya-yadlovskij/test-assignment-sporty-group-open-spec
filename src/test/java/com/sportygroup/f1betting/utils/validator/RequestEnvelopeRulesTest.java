package com.sportygroup.f1betting.utils.validator;

import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests required fields in request envelopes. */
class RequestEnvelopeRulesTest {
    /** A missing winning driver is rejected by the reusable envelope rule. */
    @Test
    void missingWinnerIsRejectedByReusableRule() throws Exception {
        java.lang.reflect.Method method;
        try {
            method = RequestEnvelopeRules.class.getMethod("requireWinningDriver", Integer.class);
        } catch (NoSuchMethodException missing) {
            method = null;
        }
        assertNotNull(method, "winning driver rule must be reusable");
        var target = method;
        var error = assertThrows(InvocationTargetException.class, () -> target.invoke(null, new Object[]{null}));
        assertEquals("Winning driver number is required", error.getCause().getMessage());
    }

    /** A missing bet data payload is rejected by the reusable envelope rule. */
    @Test
    void missingBetDataIsRejectedByReusableRule() throws Exception {
        Class<?> rules;
        try {
            rules = Class.forName("com.sportygroup.f1betting.utils.validator.RequestEnvelopeRules");
        } catch (ClassNotFoundException missing) {
            rules = null;
        }
        assertNotNull(rules, "request envelope rules must be reusable");
        var method = rules.getMethod("requireBetData", Object.class);
        var error = assertThrows(InvocationTargetException.class, () -> method.invoke(null, new Object[]{null}));
        assertEquals("Bet request data is required", error.getCause().getMessage());
    }
}
