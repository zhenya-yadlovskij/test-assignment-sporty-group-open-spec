package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.service.bet.BetPlacementRequest;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.service.bet.ValidatedBet;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import com.sportygroup.f1betting.domain.EurAmount;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import jakarta.validation.Validator;

/** Validates bet selections, referenced resources and signed quotes before placement. */
@Service
public class BetPlacementValidator {
    /** Resolves events and participant registrations. */
    private final BetPlacementRepository repository;
    /** Authenticates odds quotes. */
    private final OddsQuoteSigner quoteSigner;
    /** Supplies the instant used to check quote expiry. */
    private final Clock clock;
    /** Evaluates the request's identifier and selection constraints. */
    private final BetSelectionShape shape;
    /** Evaluates resource, quote and method parameter constraints. */
    private final Validator validator;

    /** Constructs the Spring-managed validator from the configured signing secret. */
    @Autowired
    public BetPlacementValidator(
            BetPlacementRepository repository,
            Clock clock,
            @Value("${F1_QUOTES_SIGNING_SECRET}") String quoteSigningSecret,
            Validator validator) {
        this(repository, new OddsQuoteSigner(quoteSigningSecret, validator), clock, validator);
    }

    /** Constructs a validator with an explicitly supplied quote signer. */
    public BetPlacementValidator(BetPlacementRepository repository, OddsQuoteSigner quoteSigner,
                                  Clock clock, Validator validator) {
        this.repository = repository;
        this.quoteSigner = quoteSigner;
        this.clock = clock;
        this.validator = validator;
        this.shape = new BetSelectionShape(validator);
    }

    /** Checks that the request has valid user and event identifiers. */
    public boolean validIdentifiers(BetPlacementRequest request) {
        return shape.validIdentifiers(request);
    }

    /** Evaluates the placement contract's idempotency-key constraint. */
    public boolean validKey(BetPlacementService service, BetPlacementRequest request, String key) {
        try {
            var method = BetPlacementService.class.getMethod("place", BetPlacementRequest.class, String.class);
            return validator.forExecutables().validateParameters(service, method, new Object[]{request, key}).isEmpty();
        } catch (NoSuchMethodException exception) {
            throw new IllegalStateException("Bet placement contract is unavailable", exception);
        }
    }

    /** Validates a bet, resolving its event identifier from the repository. */
    public ValidatedBet validate(BetPlacementRequest request) {
        return validate(request, null);
    }

    /** Validates using the event row already locked for this request, when available. */
    public ValidatedBet validate(BetPlacementRequest request, java.util.UUID lockedEventId) {
        if (!shape.validSelection(request)) {
            throw new IllegalArgumentException("Invalid bet selection");
        }
        long stakeCents = EurAmount.toCents(request.stakeEur());
        if (!validator.validateProperty(request, "userId", UserExistence.class).isEmpty()) {
            throw new BetResourceNotFoundException("Unknown user");
        }
        if (!validator.validateProperty(request, "eventDocumentId", EventExistence.class).isEmpty()) {
            throw new BetResourceNotFoundException("Unknown event");
        }
        var eventId = lockedEventId != null ? lockedEventId : repository.eventId(request.eventDocumentId())
                .orElseThrow(() -> new BetResourceNotFoundException("Unknown event"));
        if (!validator.validate(new ParticipantSelection(eventId, request.driverNumber())).isEmpty()) {
            throw new BetResourceNotFoundException("Driver is not registered for event");
        }
        var claims = quoteSigner.verify(request.quoteToken());
        if (!validator.validate(new QuoteSelection(
                claims, request.eventDocumentId(), request.driverNumber())).isEmpty()) {
            throw new IllegalArgumentException("Odds quote does not match selection");
        }
        if (!validator.validate(new QuoteExpiry(claims.expiresAt(), clock.instant())).isEmpty()) {
            throw new IllegalArgumentException("Odds quote has expired");
        }
        return new ValidatedBet(request.userId(), eventId, request.eventDocumentId(),
                request.driverNumber(), stakeCents, claims.odds(), request.quoteToken());
    }
}
