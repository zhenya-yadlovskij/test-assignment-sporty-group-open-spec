package com.sportygroup.f1betting.application.bet;

import java.util.UUID;

public record BetPlacementRequest(
        UUID userId,
        UUID eventDocumentId,
        int driverNumber,
        String stakeEur,
        String quoteToken) {}
