package com.sportygroup.f1betting.service.outcome;

public class OutcomeUnauthorizedException extends RuntimeException {
    public OutcomeUnauthorizedException() {
        super("A valid trusted outcome credential is required");
    }
}
