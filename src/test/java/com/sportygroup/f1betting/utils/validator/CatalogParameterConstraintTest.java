package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Tests the reusable constraint on catalog query parameter names. */
class CatalogParameterConstraintTest {
    /** An unsupported query parameter produces a constraint violation. */
    @Test
    void unsupportedParameterViolatesConstraint() throws Exception {
        Class<?> type;
        try {
            type = Class.forName("com.sportygroup.f1betting.utils.validator.CatalogParameter");
        } catch (ClassNotFoundException missing) {
            type = null;
        }
        assertNotNull(type, "catalog parameter must carry a Jakarta constraint");
        var value = type.getConstructor(String.class, int.class).newInstance("unsupported", 1);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validate(value).isEmpty());
        }
    }
}
