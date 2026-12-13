package com.sportygroup.f1betting.service.outcome;

import com.sportygroup.f1betting.exceptions.outcome.OutcomeConflictException;

import java.util.UUID;
import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Records outcomes and settles pending bets. */
public interface OutcomeService {
    /**
     * Records the winner for an event and returns its settlement; an identical
     * retry returns the existing result. The event ID must be non-null and the
     * driver number positive. Recording and settlement must be atomic, using a
     * transaction that rolls back all writes on failure.
     *
     * @throws IllegalArgumentException if the ID or driver number is invalid
     * @throws OutcomeConflictException if the event cannot be settled or has a different outcome
     * @throws BetResourceNotFoundException if the event or participant does not exist
     */
    OutcomeResult record(@NotNull UUID eventDocumentId, @Positive int winningDriverNumber);
}
