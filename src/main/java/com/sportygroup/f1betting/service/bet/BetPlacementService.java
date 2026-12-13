package com.sportygroup.f1betting.service.bet;

import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;

import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;

import com.sportygroup.f1betting.exceptions.bet.InsufficientFundsException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Places bets with idempotent retry semantics. */
public interface BetPlacementService {
    /**
     * Places a bet, or returns the original confirmation for an identical retry.
     * The request, user and event IDs must be non-null; the key must be nonblank
     * and at most 200 characters, and the stake must be a valid EUR amount.
     * A successful new placement persists the bet and debits the balance atomically.
     * Implementations must execute locking, validation, debit and insertion in one
     * transaction and roll back all writes on failure.
     *
     * @throws IllegalArgumentException if the request shape or amount is invalid
     * @throws BetPlacementConflictException if the key conflicts or the bet cannot be placed
     * @throws BetResourceNotFoundException if a required resource does not exist
     * @throws InsufficientFundsException if the balance cannot cover the stake
     */
    BetConfirmationResult place(BetPlacementRequest request, @NotBlank @Size(max = 200) String idempotencyKey);
}
