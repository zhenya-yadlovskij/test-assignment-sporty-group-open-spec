package com.sportygroup.f1betting.application.catalog;

import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderSession;

import java.util.List;
import java.util.Optional;

public interface EventCatalog {
    void discover(String providerNamespace, ProviderSession session);

    CatalogSelection select(CatalogQuery query, java.time.Instant asOf);

    Optional<List<ProviderParticipant>> findRoster(java.util.UUID eventId);

    List<ProviderParticipant> persistRosterIfAbsent(
            java.util.UUID eventId, List<ProviderParticipant> participants);

    boolean hasOutcome(java.util.UUID eventId);

    record CatalogSelection(List<CatalogRecord> events, long total) {}

    record CatalogRecord(
            java.util.UUID id,
            java.util.UUID documentId,
            String sessionName,
            String sessionType,
            int year,
            String country,
            java.time.Instant startsAt,
            java.time.Instant endsAt,
            String providerSessionKey,
            boolean cancelled,
            boolean hasOutcome) {}
}
