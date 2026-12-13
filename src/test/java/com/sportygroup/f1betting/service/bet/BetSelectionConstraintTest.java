package com.sportygroup.f1betting.service.bet;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests bean constraints on bet selection identifiers and driver number. */
class BetSelectionConstraintTest {
    /** A missing event identifier violates the selection constraint. */
    @Test
    void missingEventViolatesSelectionConstraint() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = new BetPlacementRequest(UUID.randomUUID(), null, 44, "1.00", "quote");
            assertEquals(1, factory.getValidator().validateProperty(request, "eventDocumentId").size());
        }
    }

    /** A missing user identifier violates the selection constraint. */
    @Test
    void missingUserViolatesSelectionConstraint() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = new BetPlacementRequest(null, UUID.randomUUID(), 44, "1.00", "quote");
            assertEquals(1, factory.getValidator().validateProperty(request, "userId").size());
        }
    }

    /** A nonpositive driver number violates the selection constraint. */
    @Test
    void nonPositiveDriverNumberViolatesSelectionConstraint() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = new BetPlacementRequest(UUID.randomUUID(), UUID.randomUUID(), 0, "1.00", "quote");
            var violations = factory.getValidator().validateProperty(request, "driverNumber");
            assertEquals(1, violations.size());
        }
    }
}
