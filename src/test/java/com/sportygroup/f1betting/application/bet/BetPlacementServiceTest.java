package com.sportygroup.f1betting.application.bet;

import com.sportygroup.f1betting.adapter.persistence.JdbcBetPlacementRepository;
import com.sportygroup.f1betting.application.catalog.OddsQuoteSigner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class BetPlacementServiceTest {
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID EVENT_DOCUMENT_ID = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private BetPlacementService service;
    private OddsQuoteSigner signer;
    private AtomicReference<Instant> currentTime;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("TRUNCATE outcomes, bets, event_participants, events CASCADE");
        jdbc.update("UPDATE user_balances SET balance_cents = 10000 WHERE user_id = ?", USER_ID);
        jdbc.update("""
                INSERT INTO events (document_id, provider_namespace, provider_session_key,
                                    session_type, season_year, country)
                VALUES (?, 'test', 'race-1', 'Race', 2025, 'Testland')
                """, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 44, 'Test Driver' FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        var txManager = new DataSourceTransactionManager(dataSource);
        var repository = new JdbcBetPlacementRepository(dataSource);
        currentTime = new AtomicReference<>(NOW);
        var clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentTime.get();
            }
        };
        signer = new OddsQuoteSigner(SECRET);
        var validator = new BetPlacementValidator(repository, signer, clock);
        service = new BetPlacementService(repository, validator, txManager);
    }

    @Test
    void placesBetAtQuotedOddsAndDebitsBalanceAtomically() {
        var request = new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "12.50",
                signer.issue(EVENT_DOCUMENT_ID, 44, 3, NOW.plusSeconds(900)));

        var confirmation = service.place(request, "request-1");

        assertEquals(3, confirmation.acceptedOdds());
        assertEquals(8_750, confirmation.balanceAfterCents());
        assertEquals(8_750, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    @Test
    void retriesAnAcceptedRequestWithTheOriginalConfirmation() {
        var request = request("12.50", 3);
        var first = service.place(request, "retry-key");
        currentTime.set(NOW.plusSeconds(901));

        var replay = service.place(request, "retry-key");

        assertEquals(first, replay);
        assertEquals(8_750, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    @Test
    void rejectsReuseOfAnIdempotencyKeyWithDifferentPayload() {
        service.place(request("12.50", 3), "same-key");

        assertThrows(BetPlacementConflictException.class,
                () -> service.place(request("12.51", 3), "same-key"));
        assertEquals(8_750, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    @Test
    void permitsAnExactBalanceStake() {
        var confirmation = service.place(request("100.00", 2), "exact-balance");

        assertEquals(0, confirmation.balanceAfterCents());
        assertEquals(0, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
    }

    @Test
    void concurrentWagersCannotOverdrawOneBalance() throws Exception {
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 1, 'Another Driver' FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> placeAfter(start, "race-a", 44));
            var second = executor.submit(() -> placeAfter(start, "race-b", 1));
            start.countDown();
            var firstResult = first.get(10, TimeUnit.SECONDS);
            var secondResult = second.get(10, TimeUnit.SECONDS);

            assertNotEquals(firstResult.accepted(), secondResult.accepted());
        }
        assertEquals(3_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    private PlaceResult placeAfter(CountDownLatch start, String key, int driverNumber) {
        try {
            assertTrue(start.await(5, TimeUnit.SECONDS));
            service.place(new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, driverNumber, "70.00",
                    signer.issue(EVENT_DOCUMENT_ID, driverNumber, 3, NOW.plusSeconds(900))), key);
            return new PlaceResult(true);
        } catch (InsufficientFundsException exception) {
            return new PlaceResult(false);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private BetPlacementRequest request(String amount, int odds) {
        return new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, amount,
                signer.issue(EVENT_DOCUMENT_ID, 44, odds, NOW.plusSeconds(900)));
    }

    private record PlaceResult(boolean accepted) {}
}
