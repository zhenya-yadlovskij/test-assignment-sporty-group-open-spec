package com.sportygroup.f1betting.service.bet;

import java.util.UUID;

/**
 * Bet selection and quote data after validation, ready for persistence.
 * @param userId user placing the bet
 * @param eventId internal database identifier of the event
 * @param eventDocumentId public document identifier of the event
 * @param driverNumber selected driver number
 * @param stakeCents validated stake in EUR cents
 * @param odds accepted odds from the quote
 * @param quoteToken signed quote supplied with the request
 */
public record ValidatedBet(
        UUID userId,
        UUID eventId,
        UUID eventDocumentId,
        int driverNumber,
        long stakeCents,
        int odds,
        String quoteToken) {}
