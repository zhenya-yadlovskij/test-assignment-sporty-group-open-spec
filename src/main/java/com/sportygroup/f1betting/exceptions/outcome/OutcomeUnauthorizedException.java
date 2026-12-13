package com.sportygroup.f1betting.exceptions.outcome;

/** Signals that an outcome request lacks a valid trusted credential. */
public class OutcomeUnauthorizedException extends RuntimeException {
    /** Creates the standard outcome-authorization failure. */
    public OutcomeUnauthorizedException() {
        super("A valid trusted outcome credential is required");
    }
}
