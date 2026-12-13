package com.sportygroup.f1betting.exceptions.bet;

/** Signals that a bet cannot be placed because its current state conflicts with the request. */
public class BetPlacementConflictException extends RuntimeException {
    /** Creates a conflict with an explanation suitable for the caller. */
    public BetPlacementConflictException(String message) {
        super(message);
    }
}
