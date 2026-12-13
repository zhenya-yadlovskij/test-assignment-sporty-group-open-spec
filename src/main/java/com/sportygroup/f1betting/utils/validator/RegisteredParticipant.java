package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires the driver to be registered for the event. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = RegisteredParticipantValidator.class)
public @interface RegisteredParticipant {
    /** Default violation message for an unregistered driver. */
    String message() default "Driver is not registered for event";
    /** Validation groups to which this constraint belongs. */
    Class<?>[] groups() default {};
    /** Payload metadata associated with violations. */
    Class<? extends Payload>[] payload() default {};
}
