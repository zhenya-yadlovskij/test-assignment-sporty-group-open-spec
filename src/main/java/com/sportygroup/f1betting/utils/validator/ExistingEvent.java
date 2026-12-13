package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires the selected event to exist. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ExistingEventValidator.class)
public @interface ExistingEvent {
    /** Default violation message for an unknown event. */
    String message() default "Unknown event";
    /** Validation groups to which this constraint belongs. */
    Class<?>[] groups() default {};
    /** Payload metadata associated with violations. */
    Class<? extends Payload>[] payload() default {};
}
