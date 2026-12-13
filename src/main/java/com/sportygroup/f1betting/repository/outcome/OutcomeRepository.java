package com.sportygroup.f1betting.repository.outcome;

import com.sportygroup.f1betting.service.outcome.OutcomeResult;
import java.time.Instant;
import java.util.UUID;

/** Persistence operations for recording outcomes and settling bets. */
public interface OutcomeRepository {
    /** Locks the event identified by its public document identifier. */
    LockedEvent lockEvent(UUID eventDocumentId);

    /** Finds an existing settlement by internal event identifier, or returns null. */
    OutcomeResult findOutcome(UUID eventId);

    /** Checks whether the proposed winner belongs to the event roster. */
    boolean participantExists(UUID eventId, int driverNumber);

    /** Inserts an outcome with initially zero settlement totals. */
    OutcomeResult insertOutcome(UUID eventId, UUID eventDocumentId, int winningDriverNumber);

    /** Settles pending bets and updates the outcome's payout totals. */
    OutcomeResult settlePendingBets(UUID eventId, int winningDriverNumber);

    /**
     * Event state obtained while holding its database row lock.
     * @param eventId internal event identifier
     * @param endsAt scheduled end time
     * @param cancelled whether the event is cancelled
     */
    record LockedEvent(UUID eventId, Instant endsAt, boolean cancelled) {}
}
