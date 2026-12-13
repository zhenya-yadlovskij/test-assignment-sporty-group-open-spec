package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import java.util.UUID;

/**
 * A verified quote and the event and driver selected by the caller.
 * @param claims authenticated quote claims
 * @param eventDocumentId requested public event identifier
 * @param driverNumber requested driver number
 */
@MatchingQuote
public record QuoteSelection(OddsQuoteSigner.Claims claims, UUID eventDocumentId, int driverNumber) {}
