package com.sportygroup.f1betting.service.outcome;

import com.sportygroup.f1betting.exceptions.outcome.OutcomeConflictException;

import com.sportygroup.f1betting.repository.outcome.OutcomeRepository;
import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.validation.Validator;
import com.sportygroup.f1betting.utils.validator.OutcomeShape;
import jakarta.annotation.PreDestroy;

import java.time.Clock;
import java.util.UUID;

/** Records event outcomes and settles pending bets transactionally. */
@Service
public class OutcomeServiceImpl implements OutcomeService, AutoCloseable {
    /** Locks events and persists outcome and settlement data. */
    private final OutcomeRepository repository;
    /** Supplies the current instant for event completion checks. */
    private final Clock clock;
    /** Wraps outcome recording and settlement in one transaction. */
    private final TransactionTemplate transaction;
    /** Validates outcome input and winner eligibility. */
    private final OutcomeShape shape;

    /** Directly constructed instances own a validator factory and must be closed. */
    public OutcomeServiceImpl(
            OutcomeRepository repository, Clock clock, PlatformTransactionManager transactionManager) {
        this(repository, clock, transactionManager, OutcomeShape.standalone(repository));
    }

    /** Creates a Spring-managed service using the injected bean validator. */
    @Autowired
    public OutcomeServiceImpl(OutcomeRepository repository, Clock clock,
                              PlatformTransactionManager transactionManager, Validator validator) {
        this(repository, clock, transactionManager, new OutcomeShape(validator));
    }

    /** Initializes the service with its outcome validation strategy. */
    private OutcomeServiceImpl(OutcomeRepository repository, Clock clock,
                               PlatformTransactionManager transactionManager, OutcomeShape shape) {
        this.repository = repository;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.shape = shape;
    }

    /** Releases a validator factory owned by a standalone service. */
    @Override
    @PreDestroy
    public void close() {
        shape.close();
    }

    /** Records a valid winner and settles bets, returning an existing identical outcome on retry. */
    public OutcomeResult record(UUID eventDocumentId, int winningDriverNumber) {
        shape.validate(this, eventDocumentId, winningDriverNumber);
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
            if (!shape.participantExists(event.eventId(), winningDriverNumber)) {
                throw new BetResourceNotFoundException("Winning driver is not registered for event");
            }
            repository.insertOutcome(event.eventId(), eventDocumentId, winningDriverNumber);
            return repository.settlePendingBets(event.eventId(), winningDriverNumber);
        });
    }
}
