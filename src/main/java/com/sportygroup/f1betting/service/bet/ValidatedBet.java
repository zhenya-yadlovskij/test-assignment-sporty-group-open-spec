package com.sportygroup.f1betting.service.bet;

import java.util.UUID;

public record ValidatedBet(
        UUID userId,
        UUID eventId,
        UUID eventDocumentId,
        int driverNumber,
        long stakeCents,
        int odds,
        String quoteToken) {}
