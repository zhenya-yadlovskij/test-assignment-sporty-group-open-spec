package com.sportygroup.f1betting.service.provider;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import com.sportygroup.f1betting.utils.validator.ProviderSettingsRules;

import java.net.URI;
import java.time.Duration;

/**
 * Configuration for the OpenF1 endpoint, request budget and timeout.
 * @param baseUrl OpenF1 API base URI
 * @param maxRequests maximum requests in the configured window
 * @param requestWindow duration of the request budget window
 * @param timeout timeout applied to provider requests
 */
@ConfigurationProperties(prefix = "f1.provider.openf1")
public record ProviderSettings(
        @DefaultValue("https://api.openf1.org/v1") URI baseUrl,
        @DefaultValue("60") int maxRequests,
        @DefaultValue("PT1M") Duration requestWindow,
        @DefaultValue("PT3S") Duration timeout) {

    /** Validates the endpoint and request limits when settings are constructed. */
    public ProviderSettings {
        ProviderSettingsRules.validate(baseUrl, maxRequests, requestWindow, timeout);
    }
}
