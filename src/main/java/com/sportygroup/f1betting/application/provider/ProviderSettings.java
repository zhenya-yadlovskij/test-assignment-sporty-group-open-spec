package com.sportygroup.f1betting.application.provider;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(prefix = "f1.provider.openf1")
public record ProviderSettings(
        @DefaultValue("https://api.openf1.org/v1") URI baseUrl,
        @DefaultValue("60") int maxRequests,
        @DefaultValue("PT1M") Duration requestWindow,
        @DefaultValue("PT3S") Duration timeout) {

    public ProviderSettings {
        if (baseUrl == null || maxRequests < 1 || requestWindow == null || requestWindow.isZero()
                || requestWindow.isNegative() || timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("OpenF1 provider settings must be positive and complete");
        }
    }
}
