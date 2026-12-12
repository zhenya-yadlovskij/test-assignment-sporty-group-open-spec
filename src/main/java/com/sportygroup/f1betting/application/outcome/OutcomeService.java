package com.sportygroup.f1betting.application.outcome;

import com.sportygroup.f1betting.application.bet.BetResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.UUID;

@Service
public class OutcomeService {
    private final OutcomeRepository repository;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public OutcomeService(
            OutcomeRepository repository, Clock clock, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public OutcomeResult record(UUID eventDocumentId, int winningDriverNumber) {
        if (eventDocumentId == null || winningDriverNumber <= 0) {
            throw new IllegalArgumentException("Invalid outcome request");
        }
        return transaction.execute(status -> {
            var event = repository.lockEvent(eventDocumentId);
            var existing = repository.findOutcome(event.eventId());
            if (existing != null) {
                if (existing.winningDriverNumber() == winningDriverNumber) {
                    return existing;
                }
                throw new OutcomeConflictException("A different outcome is already recorded");
            }
            if (event.cancelled()) {
                throw new OutcomeConflictException("Cancelled events cannot be settled");
            }
            if (event.endsAt() == null || event.endsAt().isAfter(clock.instant())) {
                throw new OutcomeConflictException("Event has not finished");
            }
            if (!repository.participantExists(event.eventId(), winningDriverNumber)) {
                throw new BetResourceNotFoundException("Winning driver is not registered for event");
            }
            repository.insertOutcome(event.eventId(), eventDocumentId, winningDriverNumber);
            return repository.settlePendingBets(event.eventId(), winningDriverNumber);
        });
    }
}
