package com.sportygroup.f1betting.application.outcome;

import java.time.Instant;
import java.util.UUID;

public interface OutcomeRepository {
    LockedEvent lockEvent(UUID eventDocumentId);

    OutcomeResult findOutcome(UUID eventId);

    boolean participantExists(UUID eventId, int driverNumber);

    OutcomeResult insertOutcome(UUID eventId, UUID eventDocumentId, int winningDriverNumber);

    OutcomeResult settlePendingBets(UUID eventId, int winningDriverNumber);

    record LockedEvent(UUID eventId, Instant endsAt, boolean cancelled) {}
}
