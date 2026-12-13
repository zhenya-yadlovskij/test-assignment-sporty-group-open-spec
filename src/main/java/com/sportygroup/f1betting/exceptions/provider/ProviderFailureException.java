package com.sportygroup.f1betting.exceptions.provider;

/** Signals that the external event provider could not fulfil a request. */
public class ProviderFailureException extends RuntimeException {
    /** Creates a provider failure with an explanation. */
    public ProviderFailureException(String message) {
        super(message);
    }

    /** Creates a provider failure retaining the underlying cause. */
    public ProviderFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
