package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Checks quote expiry against the already captured application-clock instant. */
public final class UnexpiredQuoteValidator implements ConstraintValidator<UnexpiredQuote, QuoteExpiry> {
    /** Accepts null or a quote whose expiry is strictly after the evaluation instant. */
    @Override
    public boolean isValid(QuoteExpiry expiry, ConstraintValidatorContext context) {
        return expiry == null || expiry.now().isBefore(expiry.expiresAt());
    }
}
