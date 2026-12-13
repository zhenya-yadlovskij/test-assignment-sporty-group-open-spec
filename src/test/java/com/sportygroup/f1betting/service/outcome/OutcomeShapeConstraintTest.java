package com.sportygroup.f1betting.service.outcome;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;

/** Tests executable constraints on outcome service input. */
class OutcomeShapeConstraintTest {
    /** The service contract rejects a nonpositive winning driver. */
    @Test
    void nonPositiveWinnerViolatesOutcomeConstraint() throws Exception {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            OutcomeService service = (event, driver) -> null;
            var record = OutcomeService.class.getMethod("record", UUID.class, int.class);
            assertFalse(factory.getValidator().forExecutables()
                    .validateParameters(service, record, new Object[]{UUID.randomUUID(), 0}).isEmpty());
        }
    }

    /** The service contract rejects a missing event identifier. */
    @Test
    void missingEventViolatesOutcomeConstraint() throws Exception {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            OutcomeService service = (event, driver) -> null;
            var record = OutcomeService.class.getMethod("record", UUID.class, int.class);
            assertFalse(factory.getValidator().forExecutables()
                    .validateParameters(service, record, new Object[]{null, 1}).isEmpty());
        }
    }
}
