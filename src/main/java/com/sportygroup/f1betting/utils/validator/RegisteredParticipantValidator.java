package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;

/** Checks participant registration using the injected placement repository. */
@RequiredArgsConstructor
public final class RegisteredParticipantValidator
        implements ConstraintValidator<RegisteredParticipant, ParticipantSelection> {
    /** Looks up driver registration for the selected event. */
    private final BetPlacementRepository repository;

    /** Accepts null or a driver registered for the selected event. */
    @Override
    public boolean isValid(ParticipantSelection selection, ConstraintValidatorContext context) {
        return selection == null || repository.participantExists(selection.eventId(), selection.driverNumber());
    }
}
