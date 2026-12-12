package com.sportygroup.f1betting.application.provider;

import java.time.Instant;

public record ProviderSession(
        String providerSessionKey,
        String sessionType,
        String sessionName,
        int year,
        String country,
        Instant startsAt,
        Instant endsAt,
        boolean cancelled) {
}
