package com.sportygroup.f1betting.service.bet;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;
import com.sportygroup.f1betting.utils.validator.ExistingUser;
import com.sportygroup.f1betting.utils.validator.UserExistence;
import com.sportygroup.f1betting.utils.validator.ExistingEvent;
import com.sportygroup.f1betting.utils.validator.EventExistence;
import java.util.UUID;

/**
 * User, event, driver, stake and quote submitted for bet placement.
 * @param userId identity of the user placing the bet
 * @param eventDocumentId public identifier of the selected event
 * @param driverNumber number of the selected driver
 * @param stakeEur requested stake expressed as a decimal EUR string
 * @param quoteToken signed odds quote accompanying the selection
 */
public record BetPlacementRequest(
        @NotNull @ExistingUser(groups = UserExistence.class) UUID userId,
        @NotNull @ExistingEvent(groups = EventExistence.class) UUID eventDocumentId,
        @Positive int driverNumber,
        String stakeEur,
        String quoteToken) {}
