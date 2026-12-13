package com.sportygroup.f1betting.service.outcome;

import com.sportygroup.f1betting.exceptions.outcome.OutcomeConflictException;

import com.sportygroup.f1betting.service.bet.BetPlacementServiceImpl;
import com.sportygroup.f1betting.repository.outcome.OutcomeRepository;
import com.sportygroup.f1betting.repository.bet.JdbcBetPlacementRepository;
import com.sportygroup.f1betting.repository.outcome.JdbcOutcomeRepository;
import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;
import com.sportygroup.f1betting.service.bet.BetPlacementRequest;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import com.sportygroup.f1betting.utils.validator.TestValidatorFactory;
import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import org.flywaydb.core.Flyway;
import org.springframework.dao.DataAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.executable.ExecutableValidator;
import java.util.Set;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

/** Tests outcome validation, transactional settlement and concurrent retries with PostgreSQL. */
@Testcontainers
class OutcomeServiceTest {
    /** Public identifier of the settlement fixture event. */
    private static final UUID EVENT_DOCUMENT_ID = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    /** Fixed time used for event and quote checks. */
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    /** Seeded user whose bets and balance are inspected. */
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Test signing secret for placement quotes. */
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";

    /** PostgreSQL backing the settlement tests. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    /** JDBC access for fixture setup and settlement assertions. */
    private JdbcTemplate jdbc;
    /** Outcome service under test. */
    private OutcomeService service;
    /** Placement service used to create pending bets. */
    private BetPlacementService placementService;
    /** Signs quotes for fixture placements. */
    private OddsQuoteSigner signer;
    /** Repository used by outcome validation and settlement. */
    private OutcomeRepository outcomeRepository;
    /** Transaction manager used by the fixture services. */
    private DataSourceTransactionManager transactionManager;

    /** Releases a directly constructed outcome service's validator factory. */
    @AfterEach
    void closeDirectService() {
        if (service instanceof OutcomeServiceImpl implementation) {
            implementation.close();
        }
    }

    /** Migrates and populates the database and creates fixture services. */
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
                                    session_type, season_year, country, ends_at)
                VALUES (?, 'test', 'race-1', 'Race', 2025, 'Testland', ?)
                """, EVENT_DOCUMENT_ID, java.sql.Timestamp.from(NOW.minusSeconds(1)));
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 1, 'Winner' FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 44, 'Other Driver' FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        outcomeRepository = new JdbcOutcomeRepository(dataSource);
        transactionManager = new DataSourceTransactionManager(dataSource);
        service = new OutcomeServiceImpl(outcomeRepository, Clock.fixed(NOW, ZoneOffset.UTC), transactionManager);
        signer = new OddsQuoteSigner(SECRET);
        var placementRepository = new JdbcBetPlacementRepository(dataSource);
        placementService = new BetPlacementServiceImpl(placementRepository,
                new BetPlacementValidator(placementRepository, Clock.fixed(NOW, ZoneOffset.UTC), SECRET,
                        TestValidatorFactory.forRepository(placementRepository)),
                new DataSourceTransactionManager(dataSource));
    }

    /** The repository-backed participant constraint rejects an unregistered winner. */
    @Test
    void outcomeParticipantConstraintRejectsUnregisteredDriverInDatabase() throws Exception {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(OutcomeRepository.class, () -> outcomeRepository);
            context.registerBean(LocalValidatorFactoryBean.class);
            context.refresh();
            Class<?> type;
            try {
                type = Class.forName("com.sportygroup.f1betting.utils.validator.OutcomeParticipant");
            } catch (ClassNotFoundException missing) {
                type = null;
            }
            assertNotNull(type, "outcome participant must carry a Jakarta constraint");
            var eventId = jdbc.queryForObject("SELECT id FROM events WHERE document_id = ?", UUID.class, EVENT_DOCUMENT_ID);
            var participant = type.getConstructor(UUID.class, int.class).newInstance(eventId, 99);
            assertFalse(context.getBean(Validator.class).validate(participant).isEmpty());
        }
    }

    /** Spring-managed validation rejects invalid outcome parameters before a transaction. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void springManagedOutcomeServiceUsesProviderDecisionBeforeTransaction() {
        try (var context = new AnnotationConfigApplicationContext()) {
            Validator provider = mock(Validator.class);
            ExecutableValidator executable = mock(ExecutableValidator.class);
            ConstraintViolation<OutcomeService> violation = mock(ConstraintViolation.class);
            when(provider.forExecutables()).thenReturn(executable);
            when(executable.validateParameters(any(OutcomeService.class), any(), any(Object[].class)))
                    .thenReturn((Set) Set.of(violation));
            context.registerBean(Validator.class, () -> provider);
            context.registerBean(OutcomeRepository.class, () -> outcomeRepository);
            context.registerBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC));
            context.registerBean(org.springframework.transaction.PlatformTransactionManager.class, () -> transactionManager);
            context.registerBean(OutcomeServiceImpl.class);
            context.refresh();

            var error = assertThrows(IllegalArgumentException.class,
                    () -> context.getBean(OutcomeService.class).record(EVENT_DOCUMENT_ID, 1));
            assertEquals("Invalid outcome request", error.getMessage());
        }
    }

    /** A null event ID is rejected. */
    @Test
    void rejectsNullEventId() {
        assertThrows(IllegalArgumentException.class, () -> service.record(null, 1));
    }

    /** A nonpositive winning driver is rejected. */
    @Test
    void rejectsNonpositiveWinner() {
        assertThrows(IllegalArgumentException.class, () -> service.record(EVENT_DOCUMENT_ID, 0));
    }

    /** An unknown event cannot be settled. */
    @Test
    void rejectsUnknownEvent() {
        assertThrows(com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException.class,
                () -> service.record(UUID.randomUUID(), 1));
    }

    /** Placement racing settlement is either included in settlement or rejected. */
    @Test
    void placementRacingSettlementIsEitherIncludedOrRejected() throws Exception {
        var start = new CountDownLatch(1);
        var placementFailure = new AtomicReference<RuntimeException>();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var placement = executor.submit(() -> {
                await(start);
                try {
                    placementService.place(new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 1, "10.00",
                            signer.issue(EVENT_DOCUMENT_ID, 1, 2, NOW.plusSeconds(600))), "race-placement");
                } catch (RuntimeException exception) {
                    placementFailure.set(exception);
                }
            });
            var settlement = executor.submit(() -> {
                await(start);
                service.record(EVENT_DOCUMENT_ID, 1);
            });
            start.countDown();
            placement.get(10, TimeUnit.SECONDS);
            settlement.get(10, TimeUnit.SECONDS);
        }

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
        int betCount = jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class);
        if (betCount == 1) {
            assertNull(placementFailure.get());
            assertEquals("won", jdbc.queryForObject("SELECT status FROM bets", String.class));
            assertEquals(11_000, jdbc.queryForObject(
                    "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        } else {
            assertEquals(BetPlacementConflictException.class, placementFailure.get().getClass());
            assertEquals(10_000, jdbc.queryForObject(
                    "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        }
    }

    /** Concurrent identical outcome requests credit winning bets only once. */
    @Test
    void concurrentReplayCreditsWinningBetsOnlyOnce() throws Exception {
        jdbc.update("UPDATE user_balances SET balance_cents = 9_000 WHERE user_id = ?", USER_ID);
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT ?, id, 1, 1_000, 3, 'winner', 'quoted', 9_000
                FROM events WHERE document_id = ?
                """, USER_ID, EVENT_DOCUMENT_ID);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfter(start));
            var second = executor.submit(() -> recordAfter(start));
            start.countDown();
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }

        assertEquals(12_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets WHERE status = 'won'", Integer.class));
    }

    /** A credit failure rolls back settlement so a subsequent retry can succeed. */
    @Test
    void creditFailureRollsBackSettlementAndAllowsRetry() {
        jdbc.update("UPDATE user_balances SET balance_cents = 9_000 WHERE user_id = ?", USER_ID);
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT ?, id, 1, 1_000, 3, 'winner', 'quoted', 9_000
                FROM events WHERE document_id = ?
                """, USER_ID, EVENT_DOCUMENT_ID);
        jdbc.execute("""
                CREATE FUNCTION reject_balance_credit() RETURNS trigger AS $$
                BEGIN
                    IF NEW.balance_cents > OLD.balance_cents THEN
                        RAISE EXCEPTION 'injected credit failure';
                    END IF;
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbc.execute("""
                CREATE TRIGGER reject_balance_credit_trigger
                BEFORE UPDATE OF balance_cents ON user_balances
                FOR EACH ROW EXECUTE FUNCTION reject_balance_credit()
                """);

        assertThrows(DataAccessException.class, () -> service.record(EVENT_DOCUMENT_ID, 1));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM bets", String.class));
        assertEquals(9_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));

        jdbc.execute("DROP TRIGGER reject_balance_credit_trigger ON user_balances");
        jdbc.execute("DROP FUNCTION reject_balance_credit()");
        var result = service.record(EVENT_DOCUMENT_ID, 1);

        assertEquals(3_000, result.totalPayoutCents());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
        assertEquals("won", jdbc.queryForObject("SELECT status FROM bets", String.class));
        assertEquals(12_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
    }

    /** Waits for the concurrency barrier before recording the fixture outcome. */
    private OutcomeResult recordAfter(CountDownLatch start) {
        await(start);
        return service.record(EVENT_DOCUMENT_ID, 1);
    }

    /** Waits for a concurrency barrier and preserves interruption status. */
    private static void await(CountDownLatch start) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Race did not start");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /** A finished event without bets can be recorded with zero settlement totals. */
    @Test
    void recordsOutcomeForFinishedEventWithoutBets() {
        var result = service.record(EVENT_DOCUMENT_ID, 1);

        assertEquals(EVENT_DOCUMENT_ID, result.eventDocumentId());
        assertEquals(1, result.winningDriverNumber());
        assertEquals(0, result.wonBets());
        assertEquals(0, result.lostBets());
        assertEquals(0, result.totalPayoutCents());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
    }

    /** An identical outcome retry returns the original settlement summary. */
    @Test
    void identicalOutcomeRetryReturnsOriginalSummary() {
        var first = service.record(EVENT_DOCUMENT_ID, 1);

        var replay = service.record(EVENT_DOCUMENT_ID, 1);

        assertEquals(first, replay);
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
    }

    /** A conflicting retry leaves the original winner unchanged. */
    @Test
    void conflictingOutcomeDoesNotReplaceTheRecordedWinner() {
        service.record(EVENT_DOCUMENT_ID, 1);

        assertThrows(OutcomeConflictException.class, () -> service.record(EVENT_DOCUMENT_ID, 44));
        assertEquals(1, jdbc.queryForObject(
                "SELECT winning_driver_number FROM outcomes", Integer.class));
    }

    /** An event that has not finished cannot be settled. */
    @Test
    void rejectsOutcomeForAnUnfinishedEvent() {
        jdbc.update("UPDATE events SET ends_at = ? WHERE document_id = ?",
                java.sql.Timestamp.from(NOW.plusSeconds(60)), EVENT_DOCUMENT_ID);

        assertThrows(OutcomeConflictException.class, () -> service.record(EVENT_DOCUMENT_ID, 1));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
    }

    /** A cancelled event cannot be settled. */
    @Test
    void rejectsCancelledEvent() {
        jdbc.update("UPDATE events SET cancelled = TRUE WHERE document_id = ?", EVENT_DOCUMENT_ID);

        assertThrows(OutcomeConflictException.class, () -> service.record(EVENT_DOCUMENT_ID, 1));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
    }

    /** The winning driver must be in the event roster. */
    @Test
    void rejectsWinnerOutsideTheEventRoster() {
        assertThrows(com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException.class,
                () -> service.record(EVENT_DOCUMENT_ID, 7));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
    }

    /** Settlement pays winners at accepted odds and marks losers without another debit. */
    @Test
    void paysWinningBetAtAcceptedOddsAndMarksLosingBetWithoutAdditionalDebit() {
        jdbc.update("UPDATE user_balances SET balance_cents = 8750 "
                + "WHERE user_id = '00000000-0000-4000-8000-000000000001'");
        jdbc.update("UPDATE user_balances SET balance_cents = 9500 "
                + "WHERE user_id = '00000000-0000-4000-8000-000000000002'");
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT '00000000-0000-4000-8000-000000000001', id, 1, 1250, 3,
                       'winner-bet', 'accepted-quote-1', 8750
                FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT '00000000-0000-4000-8000-000000000002', id, 44, 500, 2,
                       'loser-bet', 'accepted-quote-2', 9500
                FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);

        var result = service.record(EVENT_DOCUMENT_ID, 1);

        assertEquals(1, result.wonBets());
        assertEquals(1, result.lostBets());
        assertEquals(3_750, result.totalPayoutCents());
        assertEquals(12_500, jdbc.queryForObject("""
                SELECT balance_cents FROM user_balances
                WHERE user_id = '00000000-0000-4000-8000-000000000001'
                """, Long.class));
        assertEquals(9_500, jdbc.queryForObject("""
                SELECT balance_cents FROM user_balances
                WHERE user_id = '00000000-0000-4000-8000-000000000002'
                """, Long.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM bets WHERE status = 'won'", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM bets WHERE status = 'lost'", Integer.class));
    }

    /** Multiple wins credit one user without settling bets on unrelated events. */
    @Test
    void creditsMultipleWinningBetsToOneUserWithoutSettlingUnrelatedEvents() {
        var otherEventDocumentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO events (document_id, provider_namespace, provider_session_key,
                                    session_type, season_year, country, ends_at)
                VALUES (?, 'test', 'other-race', 'Race', 2025, 'Testland', ?)
                """, otherEventDocumentId, java.sql.Timestamp.from(NOW.minusSeconds(1)));
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 1, 'Other Winner' FROM events WHERE document_id = ?
                """, otherEventDocumentId);
        jdbc.update("UPDATE user_balances SET balance_cents = 8500 "
                + "WHERE user_id = '00000000-0000-4000-8000-000000000001'");
        jdbc.update("UPDATE user_balances SET balance_cents = 9000 "
                + "WHERE user_id = '00000000-0000-4000-8000-000000000002'");
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT '00000000-0000-4000-8000-000000000001', id, 1, 1000, 2,
                       'winner-one', 'quote-one', 9000
                FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT '00000000-0000-4000-8000-000000000001', id, 1, 500, 4,
                       'winner-two', 'quote-two', 8500
                FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                SELECT '00000000-0000-4000-8000-000000000002', id, 1, 1000, 2,
                       'unrelated', 'quote-three', 9000
                FROM events WHERE document_id = ?
                """, otherEventDocumentId);

        var result = service.record(EVENT_DOCUMENT_ID, 1);

        assertEquals(2, result.wonBets());
        assertEquals(0, result.lostBets());
        assertEquals(4_000, result.totalPayoutCents());
        assertEquals(12_500, jdbc.queryForObject("""
                SELECT balance_cents FROM user_balances
                WHERE user_id = '00000000-0000-4000-8000-000000000001'
                """, Long.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM bets WHERE idempotency_key = 'unrelated' AND status = 'pending'
                """, Integer.class));
        assertEquals(9_000, jdbc.queryForObject("""
                SELECT balance_cents FROM user_balances
                WHERE user_id = '00000000-0000-4000-8000-000000000002'
                """, Long.class));
    }
}
