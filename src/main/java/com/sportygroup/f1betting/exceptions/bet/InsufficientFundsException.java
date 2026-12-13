package com.sportygroup.f1betting.exceptions.bet;

/** Signals that the user's balance cannot cover the requested stake. */
public class InsufficientFundsException extends RuntimeException {
    /** Creates the standard insufficient-balance failure. */
    public InsufficientFundsException() {
        super("Insufficient balance for this stake");
    }
}
