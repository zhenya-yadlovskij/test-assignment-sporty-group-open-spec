package com.sportygroup.f1betting.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Verifies PostgreSQL migration seeds and database integrity constraints. */
@Testcontainers
class DatabaseMigrationTest {
    /** PostgreSQL instance migrated for the test class. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    /** Migrates a fresh database before exercising its schema. */
    @BeforeAll
    static void migrateEmptyDatabase() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .load()
                .migrate();
    }

    /** Demo users are seeded with one hundred euros each. */
    @Test
    void seedsDemoUsersWithOneHundredEuros() throws Exception {
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement();
             var results = statement.executeQuery(
                     "SELECT user_id, balance_cents FROM user_balances ORDER BY user_id")) {
            assertEquals(2, countSeededRows(results));
        }
    }

    /** The schema rejects negative user balances. */
    @Test
    void rejectsNegativeBalances() throws Exception {
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            assertThrows(java.sql.SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO user_balances (user_id, balance_cents) VALUES "
                            + "('00000000-0000-4000-8000-000000000099', -1)"));
        }
    }

    /** The schema rejects accepted odds outside the supported range. */
    @Test
    void rejectsBetOddsOutsideTheSupportedRange() throws Exception {
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            var eventId = insertEvent(statement, "odds-check");
            statement.executeUpdate("INSERT INTO event_participants (event_id, driver_number, full_name) "
                    + "VALUES ('" + eventId + "', 1, 'Test Driver')");

            assertThrows(java.sql.SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds, "
                            + "idempotency_key, quote_token, balance_after_cents) VALUES "
                            + "('00000000-0000-4000-8000-000000000001', '" + eventId
                            + "', 1, 100, 5, 'odds-check', 'test-quote', 9900)"));
        }
    }

    /** Provider namespace and session key uniquely identify an event. */
    @Test
    void rejectsDuplicateProviderSessionIdentity() throws Exception {
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            insertEvent(statement, "duplicate-identity");

            assertThrows(java.sql.SQLException.class,
                    () -> insertEvent(statement, "duplicate-identity"));
        }
    }

    /** Inserts a fixture event with the supplied provider session key. */
    private static String insertEvent(java.sql.Statement statement, String sessionKey) throws Exception {
        try (var results = statement.executeQuery(
                "INSERT INTO events (provider_namespace, provider_session_key, session_type, season_year, country) "
                        + "VALUES ('test-provider', '" + sessionKey + "', 'Race', 2025, 'Testland') "
                        + "RETURNING id")) {
            results.next();
            return results.getString("id");
        }
    }

    /** Counts seeded user rows returned by the query. */
    private static int countSeededRows(java.sql.ResultSet results) throws Exception {
        var expectedIds = java.util.List.of(
                "00000000-0000-4000-8000-000000000001",
                "00000000-0000-4000-8000-000000000002");
        int rows = 0;
        while (results.next()) {
            assertEquals(expectedIds.get(rows), results.getString("user_id"));
            assertEquals(10_000, results.getInt("balance_cents"));
            rows++;
        }
        return rows;
    }
}
