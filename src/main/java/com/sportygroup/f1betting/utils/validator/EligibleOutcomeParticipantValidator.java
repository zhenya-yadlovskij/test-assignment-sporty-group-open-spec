package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.repository.outcome.OutcomeRepository;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;

/** Repository-backed winner eligibility check. */
@RequiredArgsConstructor
public final class EligibleOutcomeParticipantValidator
        implements ConstraintValidator<EligibleOutcomeParticipant, OutcomeParticipant> {
    /** Looks up the proposed winner in the event roster. */
    private final OutcomeRepository repository;

    /** Accepts null or a driver registered for the supplied event. */
    @Override
    public boolean isValid(OutcomeParticipant value, ConstraintValidatorContext context) {
        return value == null || repository.participantExists(value.eventId(), value.driverNumber());
    }
}
