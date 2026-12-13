package com.sportygroup.f1betting.exceptions.provider;

/** Signals that the configured OpenF1 request budget has been exhausted. */
public class ProviderRequestBudgetExceededException extends RuntimeException {
    /** Creates the standard request-budget failure. */
    public ProviderRequestBudgetExceededException() {
        super("OpenF1 request budget exhausted");
    }
}
