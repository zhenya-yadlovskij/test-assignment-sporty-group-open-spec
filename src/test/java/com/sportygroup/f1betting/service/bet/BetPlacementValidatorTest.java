package com.sportygroup.f1betting.service.bet;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import com.sportygroup.f1betting.utils.validator.TestValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolation;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

/** Tests bet selection and quote validation with a deterministic repository fixture. */
class BetPlacementValidatorTest {
    /** Test secret used to sign quotes. */
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    /** User recognized by the fixture repository. */
    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Public event identifier recognized by the fixture repository. */
    private static final UUID EVENT = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    /** Internal row identifier returned for the fixture event. */
    private static final UUID EVENT_ROW = UUID.fromString("c8c0ccae-1d01-47e3-baca-b332fb67a74f");
    /** Fixed instant used for expiry validation. */
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    /** Issues authenticated quotes for fixture requests. */
    private final OddsQuoteSigner signer = new OddsQuoteSigner(SECRET);
    /** Minimal repository fixture recognizing one user, event and driver. */
    private final BetPlacementRepository repository = new BetPlacementRepository() {
        /** Recognizes the fixture user. */
        @Override
        public boolean userExists(UUID userId) {
            return USER.equals(userId);
        }

        /** Resolves the fixture event's public identifier. */
        @Override
        public Optional<UUID> eventId(UUID documentId) {
            return EVENT.equals(documentId) ? Optional.of(EVENT_ROW) : Optional.empty();
        }

        /** Recognizes driver 44 in the fixture event. */
        @Override
        public boolean participantExists(UUID eventId, int driverNumber) {
            return EVENT_ROW.equals(eventId) && driverNumber == 44;
        }

        /** Returns the fixture event row identifier. */
        @Override
        public UUID lockEvent(UUID eventDocumentId) {
            return EVENT_ROW;
        }

        /** Leaves event-state enforcement unused by these validator tests. */
        @Override
        public void assertEventOpen(UUID eventId) {
        }

        /** Supplies no previous idempotent placement. */
        @Override
        public StoredBet findByIdempotencyKey(UUID userId, String idempotencyKey) {
            return null;
        }

        /** Supplies a fixed fixture balance. */
        @Override
        public long lockBalance(UUID userId) {
            return 10_000;
        }

        /** Supplies a synthetic identifier if insertion is requested. */
        @Override
        public UUID insertBet(ValidatedBet bet, String idempotencyKey, long balanceAfterCents) {
            return UUID.randomUUID();
        }

        /** Performs no balance mutation in this validation-only fixture. */
        @Override
        public void debit(UUID userId, long stakeCents) {
        }
    };
    /** Validator configured with the fixed clock and repository-backed constraints. */
    private final BetPlacementValidator validator = new BetPlacementValidator(
            repository, signer, Clock.fixed(NOW, ZoneOffset.UTC), TestValidatorFactory.forRepository(repository));

    /** Selection validity follows the injected Spring-managed validator's decision. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void springManagedValidationDeterminesSelectionValidity() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "test-properties", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
        Validator managedValidator = mock(Validator.class);
        ConstraintViolation<BetPlacementRequest> violation = mock(ConstraintViolation.class);
        when(managedValidator.validateProperty(any(BetPlacementRequest.class), eq("userId")))
                .thenReturn(Set.of(violation));
        context.getBeanFactory().registerSingleton("validator", managedValidator);
        context.register(BetPlacementValidator.class, ValidatorDependencies.class);
        context.refresh();

        var error = assertThrows(IllegalArgumentException.class, () -> context.getBean(BetPlacementValidator.class)
                .validate(request(USER, EVENT, 44, "1.00", "quote")));
        assertEquals("Invalid bet selection", error.getMessage());
        context.close();
    }

    /** Spring constructs the placement validator using injected dependencies. */
    @Test
    void springCreatesValidatorUsingInjectedDependencies() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "test-properties", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
        context.getBeanFactory().registerSingleton("validator",
                jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator());
        context.register(BetPlacementValidator.class, ValidatorDependencies.class);

        context.refresh();

        assertNotNull(context.getBean(BetPlacementValidator.class));
        context.close();
    }

    /** Supplies fixture dependencies for Spring validator construction. */
    @Configuration
    static class ValidatorDependencies {
        /** Provides a mock placement repository. */
        @Bean
        BetPlacementRepository repository() {
            return mock(BetPlacementRepository.class);
        }

        /** Provides a UTC clock for the managed validator. */
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    /** Valid input yields the converted stake, authenticated odds and event row. */
    @Test
    void acceptsValidBetInputsAndReturnsCentsAndAuthenticatedOdds() {
        var result = validator.validate(request(USER, EVENT, 44, "12.50",
                signer.issue(EVENT, 44, 3, NOW.plusSeconds(900))));

        assertEquals(1250, result.stakeCents());
        assertEquals(3, result.odds());
        assertEquals(EVENT_ROW, result.eventId());
    }

    /** An unrecognized user is rejected. */
    @Test
    void rejectsUnknownUser() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                UUID.randomUUID(), EVENT, 44, "1.00", quote(44, 3, NOW.plusSeconds(900)))));
    }

    /** An unrecognized event is rejected. */
    @Test
    void rejectsMissingEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, UUID.randomUUID(), 44, "1.00", quote(44, 3, NOW.plusSeconds(900)))));
    }

    /** A driver absent from the event roster is rejected. */
    @Test
    void rejectsDriverNotOnEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 1, "1.00", quote(1, 3, NOW.plusSeconds(900)))));
    }

    /** A quote is rejected at its exact expiry instant. */
    @Test
    void rejectsExpiredQuoteAtTheExpiryInstant() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", quote(44, 3, NOW))));
    }

    /** A quote for another event is rejected. */
    @Test
    void rejectsQuoteForAnotherEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", signer.issue(UUID.randomUUID(), 44, 3, NOW.plusSeconds(900)))));
    }

    /** A quote for another driver is rejected. */
    @Test
    void rejectsQuoteForAnotherDriver() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", quote(1, 3, NOW.plusSeconds(900)))));
    }

    /** A tampered quote signature is rejected. */
    @Test
    void rejectsInvalidQuoteSignature() {
        var quote = quote(44, 3, NOW.plusSeconds(900));
        var signatureStart = quote.indexOf('.') + 1;
        var tampered = quote.substring(0, signatureStart)
                + (quote.charAt(signatureStart) == 'A' ? "B" : "A")
                + quote.substring(signatureStart + 1);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                request(USER, EVENT, 44, "1.00", tampered)));
    }

    /** Signs a fixture-event quote for the supplied driver, odds and expiry. */
    private String quote(int driver, int odds, Instant expiry) {
        return signer.issue(EVENT, driver, odds, expiry);
    }

    /** Constructs a placement request from explicit fixture values. */
    private static BetPlacementRequest request(
            UUID user, UUID event, int driver, String stake, String quote) {
        return new BetPlacementRequest(user, event, driver, stake, quote);
    }
}
