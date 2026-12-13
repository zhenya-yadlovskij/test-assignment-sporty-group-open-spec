package com.sportygroup.f1betting.exceptions.outcome;

/** Signals a conflict between a requested outcome and the event's settlement state. */
public class OutcomeConflictException extends RuntimeException {
    /** Creates an outcome conflict with the supplied explanation. */
    public OutcomeConflictException(String message) {
        super(message);
    }
}
