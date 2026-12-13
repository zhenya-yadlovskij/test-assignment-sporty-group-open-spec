package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;
import java.util.UUID;

/** Checks event existence with the injected placement repository. */
@RequiredArgsConstructor
public final class ExistingEventValidator implements ConstraintValidator<ExistingEvent, UUID> {
    /** Resolves public event identifiers. */
    private final BetPlacementRepository repository;

    /** Accepts null or an event identifier present in the repository. */
    @Override
    public boolean isValid(UUID eventDocumentId, ConstraintValidatorContext context) {
        return eventDocumentId == null || repository.eventId(eventDocumentId).isPresent();
    }
}
