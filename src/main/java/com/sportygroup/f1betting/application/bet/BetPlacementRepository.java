package com.sportygroup.f1betting.application.bet;

import java.util.Optional;
import java.util.UUID;

public interface BetPlacementRepository {
    boolean userExists(UUID userId);

    Optional<UUID> eventId(UUID eventDocumentId);

    boolean participantExists(UUID eventId, int driverNumber);

    UUID lockEvent(UUID eventDocumentId);

    void assertEventOpen(UUID eventId);

    StoredBet findByIdempotencyKey(UUID userId, String idempotencyKey);

    long lockBalance(UUID userId);

    UUID insertBet(ValidatedBet bet, String idempotencyKey, long balanceAfterCents);

    void debit(UUID userId, long stakeCents);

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
