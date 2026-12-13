package com.sportygroup.f1betting.service.catalog;

import com.sportygroup.f1betting.service.provider.ProviderParticipant;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A discovered session with its betting state, roster and driver market.
 * @param documentId public event identifier
 * @param sessionName name of the provider session
 * @param sessionType provider's session category
 * @param year season year
 * @param country country associated with the session
 * @param startsAt scheduled session start
 * @param endsAt scheduled session end
 * @param bettingState availability of the session's betting market
 * @param participants provider roster for this session
 * @param driverMarket driver offers exposed for this session
 */
public record CatalogEvent(
        UUID documentId,
        String sessionName,
        String sessionType,
        int year,
        String country,
        Instant startsAt,
        Instant endsAt,
        BettingState bettingState,
        List<ProviderParticipant> participants,
        List<CatalogDriverMarket> driverMarket) {
    /** Takes defensive copies of the roster and driver market. */
    public CatalogEvent {
        participants = List.copyOf(participants);
        driverMarket = List.copyOf(driverMarket);
    }
}
