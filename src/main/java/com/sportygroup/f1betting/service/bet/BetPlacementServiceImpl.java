package com.sportygroup.f1betting.service.bet;

import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;

import com.sportygroup.f1betting.exceptions.bet.InsufficientFundsException;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import com.sportygroup.f1betting.domain.EurAmount;
import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;

/** Coordinates validation and atomic, idempotent bet placement. */
@Service
public class BetPlacementServiceImpl implements BetPlacementService {
    /** Persists bets and locks events and balances. */
    private final BetPlacementRepository repository;
    /** Validates request shape, resources and quote claims. */
    private final BetPlacementValidator validator;
    /** Runs placement and balance changes in one transaction. */
    private final TransactionTemplate transaction;

    /** Creates the placement service with its repository, validator and transaction manager. */
    public BetPlacementServiceImpl(
            BetPlacementRepository repository,
            BetPlacementValidator validator,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.validator = validator;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Validates request shape before performing transactional placement. */
    public BetConfirmationResult place(BetPlacementRequest request, String idempotencyKey) {
        validateRequestShape(request, idempotencyKey);
        return transaction.execute(status -> placeInTransaction(request, idempotencyKey));
    }

    /** Locks the event and balance, handles retries, and persists a new placement. */
    private BetConfirmationResult placeInTransaction(BetPlacementRequest request, String idempotencyKey) {
        var eventId = repository.lockEvent(request.eventDocumentId());
        var stored = repository.findByIdempotencyKey(request.userId(), idempotencyKey);
        if (stored != null && samePayload(stored, request)) {
            return confirmation(stored);
        }
        if (stored != null) {
            throw new BetPlacementConflictException("Idempotency key was already used for a different request");
        }

        repository.assertEventOpen(eventId);
        var validated = validator.validate(request, eventId);
        var balance = repository.lockBalance(request.userId());
        // A retry can arrive on another event while the first transaction holds the user's balance lock.
        stored = repository.findByIdempotencyKey(request.userId(), idempotencyKey);
        if (stored != null) {
            if (samePayload(stored, request)) {
                return confirmation(stored);
            }
            throw new BetPlacementConflictException("Idempotency key was already used for a different request");
        }
        if (balance < validated.stakeCents()) {
            throw new InsufficientFundsException();
        }

        long balanceAfter = balance - validated.stakeCents();
        repository.debit(request.userId(), validated.stakeCents());
        var documentId = repository.insertBet(validated, idempotencyKey, balanceAfter);
        return new BetConfirmationResult(documentId, validated.odds(), balanceAfter);
    }

    /** Compares the persisted selection, stake and quote with a retry. */
    private boolean samePayload(BetPlacementRepository.StoredBet stored, BetPlacementRequest request) {
        return Objects.equals(stored.eventDocumentId(), request.eventDocumentId())
                && stored.driverNumber() == request.driverNumber()
                && stored.stakeCents() == EurAmount.toCents(request.stakeEur())
                && Objects.equals(stored.quoteToken(), request.quoteToken());
    }

    /** Reconstructs the original confirmation for an identical retry. */
    private BetConfirmationResult confirmation(BetPlacementRepository.StoredBet stored) {
        return new BetConfirmationResult(stored.documentId(), stored.odds(), stored.balanceAfterCents());
    }

    /** Rejects invalid identifiers, idempotency keys and amounts before locking. */
    private void validateRequestShape(BetPlacementRequest request, String idempotencyKey) {
        if (!validator.validIdentifiers(request)) {
            throw new IllegalArgumentException("Invalid bet request");
        }
        if (!validator.validKey(this, request, idempotencyKey)) {
            throw new IllegalArgumentException("Invalid idempotency key");
        }
        // Parse before acquiring locks so malformed amounts never reach persistence.
        EurAmount.toCents(request.stakeEur());
    }
}
