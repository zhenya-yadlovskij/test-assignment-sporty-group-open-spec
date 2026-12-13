package com.sportygroup.f1betting.service.provider;

public class ProviderFailureException extends RuntimeException {
    public ProviderFailureException(String message) {
        super(message);
    }

    public ProviderFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
