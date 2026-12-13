package com.sportygroup.f1betting.utils.validator;

import java.util.UUID;

/**
 * Event row and proposed winning driver used during settlement.
 * @param eventId internal event identifier
 * @param driverNumber proposed winning driver's number
 */
@EligibleOutcomeParticipant
public record OutcomeParticipant(UUID eventId, int driverNumber) {}
