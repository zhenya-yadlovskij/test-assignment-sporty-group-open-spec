package com.sportygroup.f1betting.service.outcome;

import java.util.UUID;

public record OutcomeResult(
        UUID eventDocumentId,
        int winningDriverNumber,
        int wonBets,
        int lostBets,
        long totalPayoutCents) {}
