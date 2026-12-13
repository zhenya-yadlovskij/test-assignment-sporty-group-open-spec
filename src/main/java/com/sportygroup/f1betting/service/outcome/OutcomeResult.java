package com.sportygroup.f1betting.service.outcome;

import java.util.UUID;

/**
 * Settlement totals for an event and its winning driver.
 * @param eventDocumentId public identifier of the settled event
 * @param winningDriverNumber number of the driver recorded as winner
 * @param wonBets number of bets settled as winners
 * @param lostBets number of bets settled as losers
 * @param totalPayoutCents combined payout for winning bets, in EUR cents
 */
public record OutcomeResult(
        UUID eventDocumentId,
        int winningDriverNumber,
        int wonBets,
        int lostBets,
        long totalPayoutCents) {}
