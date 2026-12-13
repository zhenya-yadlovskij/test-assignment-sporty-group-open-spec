package com.sportygroup.f1betting.service.catalog;

import java.time.Instant;
import java.util.UUID;

/**
 * Offered odds and signed quote for a driver in an event market.
 * @param driverNumber driver's racing number
 * @param fullName driver's display name
 * @param odds offered integer odds
 * @param quoteToken signed quote binding the offer to its event and expiry
 * @param expiresAt time at which the quote ceases to be valid
 * @param eventDocumentId public identifier of the event offering this market
 */
public record CatalogDriverMarket(
        int driverNumber,
        String fullName,
        int odds,
        String quoteToken,
        Instant expiresAt,
        UUID eventDocumentId) {
}
