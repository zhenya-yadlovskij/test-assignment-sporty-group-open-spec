package com.sportygroup.f1betting.utils.validator;

import java.time.Instant;

/**
 * Quote expiry and the instant at which the quote is evaluated.
 * @param expiresAt expiry encoded in the quote
 * @param now instant used to evaluate expiry
 */
@UnexpiredQuote
public record QuoteExpiry(Instant expiresAt, Instant now) {}
