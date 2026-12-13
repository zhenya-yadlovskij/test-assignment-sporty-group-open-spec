package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.bet.BetPlacementRequest;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

/** Evaluates the selection constraints at their existing validation phases. */
@RequiredArgsConstructor
public final class BetSelectionShape {
    /** Bean validator used for individual request properties. */
    private final Validator validator;

    /** Checks the user and event identifier properties. */
    public boolean validIdentifiers(BetPlacementRequest request) {
        return request != null
                && validator.validateProperty(request, "userId").isEmpty()
                && validator.validateProperty(request, "eventDocumentId").isEmpty();
    }

    /** Checks identifiers and the selected driver number. */
    public boolean validSelection(BetPlacementRequest request) {
        return validIdentifiers(request) && validator.validateProperty(request, "driverNumber").isEmpty();
    }
}
