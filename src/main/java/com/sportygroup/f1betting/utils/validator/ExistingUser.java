package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires the selected user to exist. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ExistingUserValidator.class)
public @interface ExistingUser {
    /** Default violation message for an unknown user. */
    String message() default "Unknown user";
    /** Validation groups to which this constraint belongs. */
    Class<?>[] groups() default {};
    /** Payload metadata associated with violations. */
    Class<? extends Payload>[] payload() default {};
}
