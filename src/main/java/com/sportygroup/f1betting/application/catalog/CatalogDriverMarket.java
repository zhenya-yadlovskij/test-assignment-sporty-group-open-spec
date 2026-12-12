package com.sportygroup.f1betting.application.catalog;

import java.time.Instant;
import java.util.UUID;

public record CatalogDriverMarket(
        int driverNumber,
        String fullName,
        int odds,
        String quoteToken,
        Instant expiresAt,
        UUID eventDocumentId) {
}
