package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;
import java.util.UUID;

/** Repository-backed user lookup performed in the user-existence phase. */
@RequiredArgsConstructor
public final class ExistingUserValidator implements ConstraintValidator<ExistingUser, UUID> {
    /** Looks up the user selected for placement. */
    private final BetPlacementRepository repository;

    /** Accepts null or a user identifier present in the repository. */
    @Override
    public boolean isValid(UUID userId, ConstraintValidatorContext context) {
        return userId == null || repository.userExists(userId);
    }
}
