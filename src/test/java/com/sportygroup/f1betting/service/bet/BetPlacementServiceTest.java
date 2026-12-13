package com.sportygroup.f1betting.service.bet;

import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import com.sportygroup.f1betting.utils.validator.TestValidatorFactory;
import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;

import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;

import com.sportygroup.f1betting.exceptions.bet.InsufficientFundsException;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import com.sportygroup.f1betting.repository.bet.JdbcBetPlacementRepository;
import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.dao.DataAccessException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.core.env.MapPropertySource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Tests bet placement validation, atomic balance changes and concurrency with PostgreSQL. */
@Testcontainers
class BetPlacementServiceTest {
    /** Seeded user placing fixture bets. */
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Public identifier of the fixture event. */
    private static final UUID EVENT_DOCUMENT_ID = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    /** Initial instant for quote validation. */
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    /** Signing secret for fixture odds quotes. */
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";

    /** PostgreSQL backing the placement tests. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    /** JDBC access for arranging and inspecting fixture state. */
    private JdbcTemplate jdbc;
    /** Placement service under test. */
    private BetPlacementService service;
    /** Signs quotes for placement requests. */
    private OddsQuoteSigner signer;
    /** Mutable instant exposed by the fixture clock. */
    private AtomicReference<Instant> currentTime;
    /** Repository backing placement validation and persistence. */
    private BetPlacementRepository placementRepository;
    /** Transaction manager for the fixture data source. */
    private DataSourceTransactionManager transactionManager;
    /** Clock used by the placement validator. */
    private Clock placementClock;
    /** Counts event-identity lookup statements. */
    private final AtomicInteger eventLookupReads = new AtomicInteger();

    /** Migrates and populates PostgreSQL and configures the placement service. */
    @BeforeEach
    void setUp() {
        var physicalDataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var dataSource = new org.springframework.jdbc.datasource.AbstractDataSource() {
            /** Obtains a connection that counts event identity lookups. */
            @Override
            public java.sql.Connection getConnection() throws java.sql.SQLException {
                return counted(physicalDataSource.getConnection());
            }

            /** Obtains an authenticated connection that counts event identity lookups. */
            @Override
            public java.sql.Connection getConnection(String username, String password) throws java.sql.SQLException {
                return counted(physicalDataSource.getConnection(username, password));
            }

            /** Wraps a connection to count preparation of the event lookup query. */
            private java.sql.Connection counted(java.sql.Connection connection) {
                return (java.sql.Connection) java.lang.reflect.Proxy.newProxyInstance(
                        getClass().getClassLoader(), new Class<?>[]{java.sql.Connection.class}, (proxy, method, args) -> {
                            if (method.getName().equals("prepareStatement") && args != null && args.length > 0
                                    && "SELECT id FROM events WHERE document_id = ?".equals(args[0])) {
                                eventLookupReads.incrementAndGet();
                            }
                            try {
                                return method.invoke(connection, args);
                            } catch (java.lang.reflect.InvocationTargetException exception) {
                                throw exception.getCause();
                            }
                        });
            }
        };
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
        placementRepository = repository;
        transactionManager = txManager;
        currentTime = new AtomicReference<>(NOW);
        var clock = new Clock() {
            /** Reports the UTC zone for the fixture clock. */
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            /** Keeps the fixture clock when a zone is requested. */
            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            /** Reads the current mutable fixture instant. */
            @Override
            public Instant instant() {
                return currentTime.get();
            }
        };
        placementClock = clock;
        signer = new OddsQuoteSigner(SECRET);
        var validator = new BetPlacementValidator(repository, signer, clock, TestValidatorFactory.forRepository(repository));
        service = new BetPlacementServiceImpl(repository, validator, txManager);
    }

    /** Placement does not repeat the event identity lookup after locking. */
    @Test
    void placementReadsEventIdentityOnlyOnceAfterLocking() {
        eventLookupReads.set(0);
        service.place(request("1.00", 2), "key");
        assertEquals(1, eventLookupReads.get());
    }

    /** Signed but out-of-range odds are reported as invalid quote claims. */
    @Test
    void authenticatedOutOfRangeOddsAreReportedAsInvalidClaims() {
        var quote = signer.issue(EVENT_DOCUMENT_ID, 44, 1, NOW.plusSeconds(60));
        var error = assertThrows(IllegalArgumentException.class, () -> service.place(
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "1.00", quote), "key"));
        assertEquals("Invalid odds quote claims", error.getMessage());
    }

    /** Signature validation precedes quote selection matching. */
    @Test
    void invalidQuoteSignatureIsReportedBeforeSelection() {
        var quote = signer.issue(UUID.randomUUID(), 44, 2, NOW.plusSeconds(60));
        int signatureStart = quote.indexOf('.') + 1;
        var tampered = quote.substring(0, signatureStart)
                + (quote.charAt(signatureStart) == 'A' ? "B" : "A")
                + quote.substring(signatureStart + 1);
        var error = assertThrows(IllegalArgumentException.class, () -> service.place(
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "1.00", tampered), "key"));
        assertEquals("Invalid odds quote signature", error.getMessage());
    }

    /** A quote is expired at its exact expiry instant. */
    @Test
    void quoteExpiryConstraintRejectsQuoteAtExpiryInstant() throws Exception {
        Class<?> expiry;
        try {
            expiry = Class.forName("com.sportygroup.f1betting.utils.validator.QuoteExpiry");
        } catch (ClassNotFoundException missing) {
            expiry = null;
        }
        assertNotNull(expiry, "verified quote expiry must carry a Jakarta constraint");
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().getConstraintsForClass(expiry).isBeanConstrained());
        }
        var quote = signer.issue(EVENT_DOCUMENT_ID, 44, 2, NOW);
        var error = assertThrows(IllegalArgumentException.class, () -> service.place(
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "1.00", quote), "key"));
        assertEquals("Odds quote has expired", error.getMessage());
    }

    /** Quote selection mismatch is reported before expiry. */
    @Test
    void quoteSelectionConstraintPreservesMismatchBeforeExpiry() throws Exception {
        Class<?> selection;
        try {
            selection = Class.forName("com.sportygroup.f1betting.utils.validator.QuoteSelection");
        } catch (ClassNotFoundException missing) {
            selection = null;
        }
        assertNotNull(selection, "verified quote selection must carry a Jakarta constraint");
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().getConstraintsForClass(selection).isBeanConstrained());
        }
        var quote = signer.issue(UUID.randomUUID(), 44, 2, NOW.minusSeconds(1));
        var error = assertThrows(IllegalArgumentException.class, () -> service.place(
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "1.00", quote), "key"));
        assertEquals("Odds quote does not match selection", error.getMessage());
    }

    /** An unregistered driver is reported before an invalid quote. */
    @Test
    void unregisteredDriverIsReportedBeforeInvalidQuote() {
        var error = assertThrows(BetResourceNotFoundException.class, () -> service.place(
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 99, "1.00", "invalid"), "key"));
        assertEquals("Driver is not registered for event", error.getMessage());
    }

    /** The Spring-managed participant constraint checks the database roster. */
    @Test
    void springManagedParticipantConstraintRejectsUnregisteredDriverInDatabase() throws Exception {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(BetPlacementRepository.class, () -> placementRepository);
            context.registerBean(LocalValidatorFactoryBean.class);
            context.refresh();
            Class<?> selection;
            try {
                selection = Class.forName("com.sportygroup.f1betting.utils.validator.ParticipantSelection");
            } catch (ClassNotFoundException missing) {
                selection = null;
            }
            assertNotNull(selection, "participant selection must carry a Jakarta constraint");
            UUID rowId = jdbc.queryForObject("SELECT id FROM events WHERE document_id = ?", UUID.class, EVENT_DOCUMENT_ID);
            var value = selection.getConstructor(UUID.class, int.class).newInstance(rowId, 99);
            assertFalse(context.getBean(jakarta.validation.Validator.class).validate(value).isEmpty());
        }
    }

    /** The Spring-managed event constraint rejects an unknown event. */
    @Test
    void springManagedEventConstraintRejectsMissingEventInDatabase() throws Exception {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(BetPlacementRepository.class, () -> placementRepository);
            context.registerBean(LocalValidatorFactoryBean.class);
            context.refresh();
            var validator = context.getBean(jakarta.validation.Validator.class);
            var property = validator.getConstraintsForClass(BetPlacementRequest.class)
                    .getConstraintsForProperty("eventDocumentId");
            assertTrue(property.getConstraintDescriptors().stream()
                    .anyMatch(descriptor -> descriptor.getAnnotation().annotationType().getSimpleName().equals("ExistingEvent")));
            var group = Class.forName("com.sportygroup.f1betting.utils.validator.EventExistence");
            var request = new BetPlacementRequest(USER_ID, UUID.randomUUID(), 44, "1.00", "quote");
            assertFalse(validator.validateProperty(request, "eventDocumentId", group).isEmpty());
        }
    }

    /** The Spring-managed user constraint runs before quote validation. */
    @Test
    void springManagedUserConstraintRejectsUnknownUserBeforeQuoteValidation() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                    "test-properties", Map.of("F1_QUOTES_SIGNING_SECRET", SECRET)));
            context.registerBean(BetPlacementRepository.class, () -> placementRepository);
            context.registerBean(Clock.class, () -> placementClock);
            context.registerBean(org.springframework.transaction.PlatformTransactionManager.class, () -> transactionManager);
            context.registerBean(LocalValidatorFactoryBean.class);
            context.registerBean(BetPlacementValidator.class);
            context.registerBean(BetPlacementServiceImpl.class);
            context.refresh();

            var service = context.getBean(BetPlacementService.class);
            var error = assertThrows(BetResourceNotFoundException.class, () -> service.place(
                    new BetPlacementRequest(UUID.randomUUID(), EVENT_DOCUMENT_ID, 44, "1.00", "invalid"), "key"));
            assertEquals("Unknown user", error.getMessage());
            var property = context.getBean(jakarta.validation.Validator.class)
                    .getConstraintsForClass(BetPlacementRequest.class).getConstraintsForProperty("userId");
            assertTrue(property.getConstraintDescriptors().stream()
                    .anyMatch(descriptor -> descriptor.getAnnotation().annotationType().getSimpleName().equals("ExistingUser")));
        }
    }

    /** A blank idempotency key violates the service contract. */
    @Test
    void blankIdempotencyKeyViolatesServiceConstraint() throws Exception {
        var executable = TestValidatorFactory.forRepository(placementRepository).forExecutables();
        var place = BetPlacementService.class.getMethod("place", BetPlacementRequest.class, String.class);
        assertTrue(!executable.validateParameters(service, place, new Object[]{request("1.00", 2), " "}).isEmpty());
    }

    /** An oversized idempotency key violates the service contract. */
    @Test
    void oversizedIdempotencyKeyViolatesServiceConstraint() throws Exception {
        var executable = TestValidatorFactory.forRepository(placementRepository).forExecutables();
        var place = BetPlacementService.class.getMethod("place", BetPlacementRequest.class, String.class);
        assertTrue(!executable.validateParameters(service, place,
                new Object[]{request("1.00", 2), "a".repeat(201)}).isEmpty());
    }

    /** A missing placement request is rejected. */
    @Test
    void rejectsMissingRequest() {
        assertThrows(IllegalArgumentException.class, () -> service.place(null, "key"));
    }

    /** Invalid request identifiers and selection values are rejected. */
    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsInvalidRequestShape(BetPlacementRequest request) {
        assertThrows(IllegalArgumentException.class, () -> service.place(request, "key"));
    }

    /** Supplies malformed placement requests for shape validation. */
    private static java.util.stream.Stream<BetPlacementRequest> invalidRequests() {
        return java.util.stream.Stream.of(
                new BetPlacementRequest(null, EVENT_DOCUMENT_ID, 44, "1.00", "quote"),
                new BetPlacementRequest(USER_ID, null, 44, "1.00", "quote"),
                new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, "invalid", "quote"));
    }

    /** Invalid idempotency keys are rejected. */
    @ParameterizedTest
    @MethodSource("invalidKeys")
    void rejectsInvalidIdempotencyKey(String key) {
        assertThrows(IllegalArgumentException.class, () -> service.place(request("1.00", 2), key));
    }

    /** Supplies null, blank and oversized idempotency keys. */
    private static java.util.stream.Stream<String> invalidKeys() {
        return java.util.stream.Stream.of(null, "", "   ", "a".repeat(201));
    }

    /** A key at the maximum permitted length is accepted. */
    @Test
    void acceptsIdempotencyKeyOfMaximumLength() {
        assertEquals(9_900, service.place(request("1.00", 2), "a".repeat(200)).balanceAfterCents());
    }

    /** An event with a recorded outcome does not accept a new bet. */
    @Test
    void rejectsBetForSettledEvent() {
        jdbc.update("""
                INSERT INTO outcomes (event_id, winning_driver_number, won_bet_count, lost_bet_count,
                                      total_payout_cents)
                SELECT id, 44, 0, 0, 0 FROM events WHERE document_id = ?
                """, EVENT_DOCUMENT_ID);
        assertThrows(BetPlacementConflictException.class,
                () -> service.place(request("1.00", 2), "settled"));
    }

    /** A bet referencing an unknown event is rejected. */
    @Test
    void rejectsUnknownEvent() {
        var request = new BetPlacementRequest(USER_ID, UUID.randomUUID(), 44, "1.00", "quote");
        assertThrows(BetResourceNotFoundException.class, () -> service.place(request, "key"));
    }

    /** A stake larger than the user's balance is rejected. */
    @Test
    void rejectsStakeExceedingBalance() {
        assertThrows(InsufficientFundsException.class, () -> service.place(request("100.01", 2), "key"));
    }

    /** Failed bet insertion rolls back the balance debit. */
    @Test
    void insertionFailureRollsBackTheDebit() {
        jdbc.execute("""
                CREATE FUNCTION reject_test_bet() RETURNS trigger AS $$
                BEGIN
                    RAISE EXCEPTION 'injected insert failure';
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbc.execute("""
                CREATE TRIGGER reject_test_bet_trigger BEFORE INSERT ON bets
                FOR EACH ROW EXECUTE FUNCTION reject_test_bet()
                """);
        try {
            assertThrows(DataAccessException.class, () -> service.place(request("12.50", 3), "failure"));
            assertEquals(10_000, jdbc.queryForObject(
                    "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
        } finally {
            jdbc.execute("DROP TRIGGER reject_test_bet_trigger ON bets");
            jdbc.execute("DROP FUNCTION reject_test_bet()");
        }
    }

    /** Placement stores the quoted odds and debits the balance atomically. */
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

    /** An identical retry returns the original confirmation. */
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

    /** Reusing an idempotency key with a different payload is rejected. */
    @Test
    void rejectsReuseOfAnIdempotencyKeyWithDifferentPayload() {
        service.place(request("12.50", 3), "same-key");

        assertThrows(BetPlacementConflictException.class,
                () -> service.place(request("12.51", 3), "same-key"));
        assertEquals(8_750, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    /** A stake equal to the full balance is permitted. */
    @Test
    void permitsAnExactBalanceStake() {
        var confirmation = service.place(request("100.00", 2), "exact-balance");

        assertEquals(0, confirmation.balanceAfterCents());
        assertEquals(0, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
    }

    /** Concurrent wagers cannot overdraw the same balance. */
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

    /** Places a wager after a concurrency barrier and records whether it succeeded. */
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

    /** Creates a fixture request with the given stake and signed odds. */
    private BetPlacementRequest request(String amount, int odds) {
        return new BetPlacementRequest(USER_ID, EVENT_DOCUMENT_ID, 44, amount,
                signer.issue(EVENT_DOCUMENT_ID, 44, odds, NOW.plusSeconds(900)));
    }

    /**
     * Result of a concurrent placement attempt.
     * @param accepted whether the wager was accepted
     */
    private record PlaceResult(boolean accepted) {}
}
