package com.sportygroup.f1betting.service.bet;

public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException() {
        super("Insufficient balance for this stake");
    }
}
