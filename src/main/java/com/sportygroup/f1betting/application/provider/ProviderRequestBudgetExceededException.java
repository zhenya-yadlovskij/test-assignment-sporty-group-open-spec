package com.sportygroup.f1betting.application.provider;

public class ProviderRequestBudgetExceededException extends RuntimeException {
    public ProviderRequestBudgetExceededException() {
        super("OpenF1 request budget exhausted");
    }
}
