package com.sportygroup.f1betting.repository.catalog;

import com.sportygroup.f1betting.service.catalog.CatalogQuery;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.service.provider.ProviderSession;

import java.util.List;
import java.util.Optional;

/** Stores discovered sessions and their participant rosters. */
public interface EventCatalog {
    /** Inserts or refreshes a provider session in the catalog. */
    void discover(String providerNamespace, ProviderSession session);

    /** Selects a filtered page of sessions visible at the given instant. */
    CatalogSelection select(CatalogQuery query, java.time.Instant asOf);

    /** Returns the stored roster when one is present for the internal event. */
    Optional<List<ProviderParticipant>> findRoster(java.util.UUID eventId);

    /** Persists a roster if absent and returns the stored roster. */
    List<ProviderParticipant> persistRosterIfAbsent(
            java.util.UUID eventId, List<ProviderParticipant> participants);

    /** Checks whether an outcome has been recorded for the event. */
    boolean hasOutcome(java.util.UUID eventId);

    /**
     * Selected catalog rows and the total matching count.
     * @param events rows on the requested page
     * @param total total number of matching rows
     */
    record CatalogSelection(List<CatalogRecord> events, long total) {}

    /**
     * Stored event data needed to build a catalog response.
     * @param id internal event identifier
     * @param documentId public event identifier
     * @param sessionName provider session name
     * @param sessionType provider session category
     * @param year season year
     * @param country session country
     * @param startsAt scheduled start
     * @param endsAt scheduled end
     * @param providerSessionKey provider identifier used to retrieve the roster
     * @param cancelled whether the session was cancelled
     * @param hasOutcome whether an outcome has been recorded
     */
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
