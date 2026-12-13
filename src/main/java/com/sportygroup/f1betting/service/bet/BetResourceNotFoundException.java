package com.sportygroup.f1betting.service.bet;

public class BetResourceNotFoundException extends IllegalArgumentException {
    public BetResourceNotFoundException(String message) {
        super(message);
    }
}
