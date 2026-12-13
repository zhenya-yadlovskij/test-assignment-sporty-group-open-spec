package com.sportygroup.f1betting.service.bet;

import java.util.UUID;

public record BetConfirmationResult(UUID documentId, int acceptedOdds, long balanceAfterCents) {}
