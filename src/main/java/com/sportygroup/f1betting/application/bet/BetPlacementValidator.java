package com.sportygroup.f1betting.application.bet;

import com.sportygroup.f1betting.application.catalog.OddsQuoteSigner;
import com.sportygroup.f1betting.domain.EurAmount;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
public class BetPlacementValidator {
    private final BetPlacementRepository repository;
    private final OddsQuoteSigner quoteSigner;
    private final Clock clock;

    @Autowired
    public BetPlacementValidator(
            BetPlacementRepository repository,
            Clock clock,
            @Value("${F1_QUOTES_SIGNING_SECRET}") String quoteSigningSecret) {
        this(repository, new OddsQuoteSigner(quoteSigningSecret), clock);
    }

    BetPlacementValidator(BetPlacementRepository repository, OddsQuoteSigner quoteSigner, Clock clock) {
        this.repository = repository;
        this.quoteSigner = quoteSigner;
        this.clock = clock;
    }

    public ValidatedBet validate(BetPlacementRequest request) {
        if (request == null || request.userId() == null || request.eventDocumentId() == null
                || request.driverNumber() <= 0) {
            throw new IllegalArgumentException("Invalid bet selection");
        }
        long stakeCents = EurAmount.toCents(request.stakeEur());
        if (!repository.userExists(request.userId())) {
            throw new BetResourceNotFoundException("Unknown user");
        }
        var eventId = repository.eventId(request.eventDocumentId())
                .orElseThrow(() -> new BetResourceNotFoundException("Unknown event"));
        if (!repository.participantExists(eventId, request.driverNumber())) {
            throw new BetResourceNotFoundException("Driver is not registered for event");
        }
        var claims = quoteSigner.verify(request.quoteToken());
        if (!claims.eventDocumentId().equals(request.eventDocumentId())
                || claims.driverNumber() != request.driverNumber()) {
            throw new IllegalArgumentException("Odds quote does not match selection");
        }
        if (!clock.instant().isBefore(claims.expiresAt())) {
            throw new IllegalArgumentException("Odds quote has expired");
        }
        return new ValidatedBet(request.userId(), eventId, request.eventDocumentId(),
                request.driverNumber(), stakeCents, claims.odds(), request.quoteToken());
    }
}
