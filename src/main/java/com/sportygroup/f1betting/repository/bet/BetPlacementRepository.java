package com.sportygroup.f1betting.repository.bet;

import com.sportygroup.f1betting.service.bet.ValidatedBet;
import java.util.Optional;
import java.util.UUID;

/** Persistence operations used to validate and atomically place bets. */
public interface BetPlacementRepository {
    /** Checks whether a user balance exists. */
    boolean userExists(UUID userId);

    /** Resolves a public event identifier to its internal identifier, if present. */
    Optional<UUID> eventId(UUID eventDocumentId);

    /** Checks whether a driver is registered for the internal event. */
    boolean participantExists(UUID eventId, int driverNumber);

    /** Locks the event and returns the same internal identifier as {@link #eventId(UUID)}. */
    UUID lockEvent(UUID eventDocumentId);

    /** Rejects a cancelled event or one with an outcome. */
    void assertEventOpen(UUID eventId);

    /** Finds the user's previous placement for a key, or returns null. */
    StoredBet findByIdempotencyKey(UUID userId, String idempotencyKey);

    /** Locks the user's balance row and returns its current value in cents. */
    long lockBalance(UUID userId);

    /** Inserts a validated bet and returns its public document identifier. */
    UUID insertBet(ValidatedBet bet, String idempotencyKey, long balanceAfterCents);

    /** Debits the user's balance by the stake in cents. */
    void debit(UUID userId, long stakeCents);

    /**
     * Persisted placement data used to recognize idempotent retries.
     * @param documentId public bet identifier
     * @param eventDocumentId public event identifier
     * @param userId user who placed the bet
     * @param driverNumber selected driver
     * @param stakeCents stake in EUR cents
     * @param odds accepted odds
     * @param quoteToken original signed quote
     * @param balanceAfterCents user's balance after placement in EUR cents
     */
    record StoredBet(
            UUID documentId,
            UUID eventDocumentId,
            UUID userId,
            int driverNumber,
            long stakeCents,
            int odds,
            String quoteToken,
            long balanceAfterCents) {}
}
