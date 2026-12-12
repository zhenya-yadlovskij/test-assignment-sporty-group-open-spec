package com.sportygroup.f1betting.application.bet;

import java.util.UUID;

public record BetConfirmationResult(UUID documentId, int acceptedOdds, long balanceAfterCents) {}
