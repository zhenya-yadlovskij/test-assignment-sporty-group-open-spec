package com.sportygroup.f1betting.utils.validator;

import java.net.URI;
import java.time.Duration;

/** Validates the provider's runtime connection and rate-limit settings. */
public final class ProviderSettingsRules {
    /** Prevents construction of this static rules utility. */
    private ProviderSettingsRules() {}

    /** Rejects a missing endpoint or nonpositive request limits and durations. */
    public static void validate(URI baseUrl, int maxRequests, Duration requestWindow, Duration timeout) {
        if (baseUrl == null || maxRequests < 1 || requestWindow == null || requestWindow.isZero()
                || requestWindow.isNegative() || timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("OpenF1 provider settings must be positive and complete");
        }
    }

    /** Returns the namespace if it is nonblank, otherwise rejects it. */
    public static String requireNamespace(String namespace) {
        if (namespace == null || namespace.isBlank()) {
            throw new IllegalArgumentException("Provider namespace must not be blank");
        }
        return namespace;
    }
}
