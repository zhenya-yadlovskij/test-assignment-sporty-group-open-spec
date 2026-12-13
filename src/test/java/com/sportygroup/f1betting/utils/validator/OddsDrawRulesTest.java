package com.sportygroup.f1betting.utils.validator;

import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests validation of the random draw used for market odds. */
class OddsDrawRulesTest {
    /** A draw at the exclusive upper bound is rejected with the expected message. */
    @Test
    void drawOutsideRangeIsRejected() throws Exception {
        Class<?> type;
        try {
            type = Class.forName("com.sportygroup.f1betting.utils.validator.OddsDrawRules");
        } catch (ClassNotFoundException missing) {
            type = null;
        }
        assertNotNull(type, "odds draw rules must be reusable");
        var method = type.getMethod("requireValid", int.class);
        var error = assertThrows(InvocationTargetException.class, () -> method.invoke(null, 3));
        assertEquals("Odds draw must be in [0, 3)", error.getCause().getMessage());
    }
}
