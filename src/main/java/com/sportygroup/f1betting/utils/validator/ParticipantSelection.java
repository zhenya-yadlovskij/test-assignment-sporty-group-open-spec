package com.sportygroup.f1betting.utils.validator;

import java.util.UUID;

/**
 * Internal event row and driver pair used for the participant check.
 * @param eventId internal event identifier
 * @param driverNumber selected driver's number
 */
@RegisteredParticipant
public record ParticipantSelection(UUID eventId, int driverNumber) {}
