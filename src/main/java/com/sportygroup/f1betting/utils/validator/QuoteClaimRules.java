package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import lombok.RequiredArgsConstructor;

/** Evaluates shape constraints on already authenticated quote claims. */
@RequiredArgsConstructor
public final class QuoteClaimRules {
    /** Bean validator for constraints on authenticated claims. */
    private final Validator validator;

    /** Supports callers constructing a quote signer outside Spring. */
    public static QuoteClaimRules standalone() {
        return new QuoteClaimRules(Standalone.FACTORY.getValidator());
    }

    /** Checks the bean constraints on authenticated claims. */
    public boolean valid(OddsQuoteSigner.Claims claims) {
        return validator.validate(claims).isEmpty();
    }

    /** Checks claim constraints and canonical text representation of the expiry. */
    public boolean valid(OddsQuoteSigner.Claims claims, String expiryText) {
        return valid(claims) && claims.expiresAt().toString().equals(expiryText);
    }

    /** Lazily initializes the factory for signers constructed outside Spring. */
    private static final class Standalone {
        /** Shared standalone claim-validation factory. */
        private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    }
}
