package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires the quote to be unexpired at the supplied instant. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UnexpiredQuoteValidator.class)
public @interface UnexpiredQuote {
    /** Default violation message for an expired quote. */
    String message() default "Odds quote has expired";
    /** Validation groups to which this constraint belongs. */
    Class<?>[] groups() default {};
    /** Payload metadata associated with violations. */
    Class<? extends Payload>[] payload() default {};
}
