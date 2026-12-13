package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import com.sportygroup.f1betting.service.outcome.OutcomeServiceImpl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Tests ownership and cleanup of standalone outcome validators. */
class OutcomeShapeLifecycleTest {
    /** Directly constructed outcome services expose a close lifecycle. */
    @Test
    void directlyConstructedServiceExposesCloseLifecycle() {
        assertTrue(AutoCloseable.class.isAssignableFrom(OutcomeServiceImpl.class));
    }

    /** Closing an outcome shape closes its owned validator factory. */
    @Test
    void closesOwnedValidatorFactory() throws Exception {
        java.lang.reflect.Constructor<?> constructor;
        try {
            constructor = OutcomeShape.class.getConstructor(Validator.class, AutoCloseable.class);
        } catch (NoSuchMethodException missing) {
            constructor = null;
        }
        assertNotNull(constructor, "outcome validation must expose ownership of its factory");
        var owned = mock(AutoCloseable.class);
        var shape = (AutoCloseable) constructor.newInstance(mock(Validator.class), owned);
        shape.close();
        verify(owned).close();
    }
}
