package com.sportygroup.f1betting.application.bet;

import com.sportygroup.f1betting.application.catalog.OddsQuoteSigner;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class BetPlacementValidatorTest {
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID EVENT = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    private static final UUID EVENT_ROW = UUID.fromString("c8c0ccae-1d01-47e3-baca-b332fb67a74f");
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    private final OddsQuoteSigner signer = new OddsQuoteSigner(SECRET);
    private final BetPlacementRepository repository = new BetPlacementRepository() {
        @Override
        public boolean userExists(UUID userId) {
            return USER.equals(userId);
        }

        @Override
        public Optional<UUID> eventId(UUID documentId) {
            return EVENT.equals(documentId) ? Optional.of(EVENT_ROW) : Optional.empty();
        }

        @Override
        public boolean participantExists(UUID eventId, int driverNumber) {
            return EVENT_ROW.equals(eventId) && driverNumber == 44;
        }

        @Override
        public UUID lockEvent(UUID eventDocumentId) {
            return EVENT_ROW;
        }

        @Override
        public void assertEventOpen(UUID eventId) {
        }

        @Override
        public StoredBet findByIdempotencyKey(UUID userId, String idempotencyKey) {
            return null;
        }

        @Override
        public long lockBalance(UUID userId) {
            return 10_000;
        }

        @Override
        public UUID insertBet(ValidatedBet bet, String idempotencyKey, long balanceAfterCents) {
            return UUID.randomUUID();
        }

        @Override
        public void debit(UUID userId, long stakeCents) {
        }
    };
    private final BetPlacementValidator validator = new BetPlacementValidator(
            repository, signer, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void springCreatesValidatorUsingInjectedDependencies() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "test-properties", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
        context.register(BetPlacementValidator.class, ValidatorDependencies.class);

        context.refresh();

        assertNotNull(context.getBean(BetPlacementValidator.class));
        context.close();
    }

    @Configuration
    static class ValidatorDependencies {
        @Bean
        BetPlacementRepository repository() {
            return mock(BetPlacementRepository.class);
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Test
    void acceptsValidBetInputsAndReturnsCentsAndAuthenticatedOdds() {
        var result = validator.validate(request(USER, EVENT, 44, "12.50",
                signer.issue(EVENT, 44, 3, NOW.plusSeconds(900))));

        assertEquals(1250, result.stakeCents());
        assertEquals(3, result.odds());
        assertEquals(EVENT_ROW, result.eventId());
    }

    @Test
    void rejectsUnknownUser() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                UUID.randomUUID(), EVENT, 44, "1.00", quote(44, 3, NOW.plusSeconds(900)))));
    }

    @Test
    void rejectsMissingEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, UUID.randomUUID(), 44, "1.00", quote(44, 3, NOW.plusSeconds(900)))));
    }

    @Test
    void rejectsDriverNotOnEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 1, "1.00", quote(1, 3, NOW.plusSeconds(900)))));
    }

    @Test
    void rejectsExpiredQuoteAtTheExpiryInstant() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", quote(44, 3, NOW))));
    }

    @Test
    void rejectsQuoteForAnotherEvent() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", signer.issue(UUID.randomUUID(), 44, 3, NOW.plusSeconds(900)))));
    }

    @Test
    void rejectsQuoteForAnotherDriver() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(request(
                USER, EVENT, 44, "1.00", quote(1, 3, NOW.plusSeconds(900)))));
    }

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

    private String quote(int driver, int odds, Instant expiry) {
        return signer.issue(EVENT, driver, odds, expiry);
    }

    private static BetPlacementRequest request(
            UUID user, UUID event, int driver, String stake, String quote) {
        return new BetPlacementRequest(user, event, driver, stake, quote);
    }
}
