package com.sportygroup.f1betting.application.catalog;

import com.sportygroup.f1betting.application.provider.ProviderParticipant;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
    public CatalogEvent {
        participants = List.copyOf(participants);
        driverMarket = List.copyOf(driverMarket);
    }
}
