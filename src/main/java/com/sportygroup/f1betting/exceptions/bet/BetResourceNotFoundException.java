package com.sportygroup.f1betting.exceptions.bet;

/** Signals that a resource required for betting or settlement does not exist. */
public class BetResourceNotFoundException extends IllegalArgumentException {
    /** Creates a missing-resource failure with the supplied explanation. */
    public BetResourceNotFoundException(String message) {
        super(message);
    }
}
