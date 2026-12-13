package com.sportygroup.f1betting.service.provider;

import java.time.Instant;

/**
 * Provider session identity, schedule, location and cancellation status.
 * @param providerSessionKey identifier used to fetch this session's provider roster
 * @param sessionType session category supplied by the provider
 * @param sessionName display name supplied by the provider
 * @param year season year
 * @param country country associated with the session
 * @param startsAt scheduled start time
 * @param endsAt scheduled end time
 * @param cancelled whether the provider marks the session as cancelled
 */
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
