package com.sportygroup.f1betting.service.bet;

import java.util.UUID;

/**
 * Confirmation identifier, accepted odds and balance after a bet is placed.
 * @param documentId public bet confirmation identifier
 * @param acceptedOdds odds accepted for the bet
 * @param balanceAfterCents user's remaining balance in EUR cents
 */
public record BetConfirmationResult(UUID documentId, int acceptedOdds, long balanceAfterCents) {}
