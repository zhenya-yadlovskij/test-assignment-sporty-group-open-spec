package com.sportygroup.f1betting.repository.bet;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises placement repository lookups against migrated PostgreSQL. */
@Testcontainers
class JdbcBetPlacementRepositoryTest {
    /** Seeded user whose balance should be found. */
    private static final UUID REGISTERED_USER =
            UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Public identifier of the fixture event. */
    private static final UUID EVENT_DOCUMENT_ID =
            UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");

    /** PostgreSQL instance used for placement repository tests. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    /** JDBC access used to arrange fixture rows. */
    private JdbcTemplate jdbc;
    /** Repository under test. */
    private JdbcBetPlacementRepository repository;
    /** Internal database identifier of the fixture event. */
    private UUID eventRowId;

    /** Migrates and populates an event and participant roster. */
    @BeforeEach
    void setUpDatabase() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("TRUNCATE outcomes, bets, event_participants, events CASCADE");
        eventRowId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO events (id, document_id, provider_namespace, provider_session_key,
                                    session_type, season_year, country)
                VALUES (?, ?, 'test', 'test-event', 'Race', 2025, 'Testland')
                """, eventRowId, EVENT_DOCUMENT_ID);
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                VALUES (?, 44, 'Test Driver')
                """, eventRowId);
        repository = new JdbcBetPlacementRepository(dataSource);
    }

    /** User existence follows the provisioned balance rows. */
    @Test
    void recognizesOnlyProvisionedUserBalances() {
        assertTrue(repository.userExists(REGISTERED_USER));
        assertFalse(repository.userExists(UUID.randomUUID()));
    }

    /** A public event document identifier resolves to its internal row identifier. */
    @Test
    void resolvesPublicDocumentIdToTheInternalEventId() {
        assertEquals(eventRowId, repository.eventId(EVENT_DOCUMENT_ID).orElseThrow());
        assertFalse(repository.eventId(UUID.randomUUID()).isPresent());
    }

    /** Participant lookup recognizes drivers registered for the event. */
    @Test
    void recognizesDriverMembershipForTheResolvedEvent() {
        assertTrue(repository.participantExists(eventRowId, 44));
        assertFalse(repository.participantExists(eventRowId, 1));
        assertFalse(repository.participantExists(UUID.randomUUID(), 44));
    }
}
