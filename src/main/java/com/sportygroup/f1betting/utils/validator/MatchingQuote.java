package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires verified quote claims to match the requested selection. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MatchingQuoteValidator.class)
public @interface MatchingQuote {
    /** Default violation message for mismatched quote claims. */
    String message() default "Odds quote does not match selection";
    /** Validation groups to which this constraint belongs. */
    Class<?>[] groups() default {};
    /** Payload metadata associated with violations. */
    Class<? extends Payload>[] payload() default {};
}
