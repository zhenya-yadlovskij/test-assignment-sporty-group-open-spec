package com.sportygroup.f1betting.application.bet;

import com.sportygroup.f1betting.domain.EurAmount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;

@Service
public class BetPlacementService {
    private final BetPlacementRepository repository;
    private final BetPlacementValidator validator;
    private final TransactionTemplate transaction;

    public BetPlacementService(
            BetPlacementRepository repository,
            BetPlacementValidator validator,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.validator = validator;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public BetConfirmationResult place(BetPlacementRequest request, String idempotencyKey) {
        validateRequestShape(request, idempotencyKey);
        return transaction.execute(status -> placeInTransaction(request, idempotencyKey));
    }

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
        var validated = validator.validate(request);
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

    private boolean samePayload(BetPlacementRepository.StoredBet stored, BetPlacementRequest request) {
        return Objects.equals(stored.eventDocumentId(), request.eventDocumentId())
                && stored.driverNumber() == request.driverNumber()
                && stored.stakeCents() == EurAmount.toCents(request.stakeEur())
                && Objects.equals(stored.quoteToken(), request.quoteToken());
    }

    private BetConfirmationResult confirmation(BetPlacementRepository.StoredBet stored) {
        return new BetConfirmationResult(stored.documentId(), stored.odds(), stored.balanceAfterCents());
    }

    private void validateRequestShape(BetPlacementRequest request, String idempotencyKey) {
        if (request == null || request.userId() == null || request.eventDocumentId() == null) {
            throw new IllegalArgumentException("Invalid bet request");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            throw new IllegalArgumentException("Invalid idempotency key");
        }
        // Parse before acquiring locks so malformed amounts never reach persistence.
        EurAmount.toCents(request.stakeEur());
    }
}
