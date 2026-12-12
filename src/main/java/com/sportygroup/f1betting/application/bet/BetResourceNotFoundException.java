package com.sportygroup.f1betting.application.bet;

public class BetResourceNotFoundException extends IllegalArgumentException {
    public BetResourceNotFoundException(String message) {
        super(message);
    }
}
