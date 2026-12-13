package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Checks a verified quote against the requested event and driver. */
public final class MatchingQuoteValidator implements ConstraintValidator<MatchingQuote, QuoteSelection> {
    /** Accepts null or claims matching both the requested event and driver. */
    @Override
    public boolean isValid(QuoteSelection selection, ConstraintValidatorContext context) {
        return selection == null || (selection.claims().eventDocumentId().equals(selection.eventDocumentId())
                && selection.claims().driverNumber() == selection.driverNumber());
    }
}
