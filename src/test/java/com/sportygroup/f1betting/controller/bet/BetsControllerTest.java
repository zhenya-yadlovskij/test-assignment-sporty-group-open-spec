package com.sportygroup.f1betting.controller.bet;

import com.sportygroup.f1betting.service.bet.BetPlacementServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.f1betting.repository.bet.JdbcBetPlacementRepository;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import com.sportygroup.f1betting.utils.validator.TestValidatorFactory;
import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests bet placement HTTP responses against a migrated PostgreSQL database. */
@Testcontainers
class BetsControllerTest {
    /** Seeded user used for placement requests. */
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Public identifier of the fixture event. */
    private static final UUID EVENT_DOCUMENT_ID = UUID.fromString("5710cc77-f3a6-44be-b6b2-0ae9ae4a8d75");
    /** Fixed time used for quote validation. */
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    /** Test signing secret for accepted odds quotes. */
    private static final String SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";

    /** PostgreSQL instance used for controller integration tests. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    /** JDBC access for arranging and inspecting fixture state. */
    private JdbcTemplate jdbc;
    /** MVC dispatcher configured for bet placement. */
    private MockMvc mvc;
    /** Signs quotes accepted by the fixture service. */
    private OddsQuoteSigner signer;

    /** Migrates the database and configures the placement endpoint. */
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

        var repository = new JdbcBetPlacementRepository(dataSource);
        var signer = new OddsQuoteSigner(SECRET);
        var validator = new BetPlacementValidator(repository,
                Clock.fixed(NOW, ZoneOffset.UTC), SECRET, TestValidatorFactory.forRepository(repository));
        var service = new BetPlacementServiceImpl(repository, validator, new DataSourceTransactionManager(dataSource));
        var mapper = new ObjectMapper().registerModule(new JsonNullableModule());
        mvc = MockMvcBuilders.standaloneSetup(new BetsController(service))
                .setControllerAdvice(new BetExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .build();
        this.signer = signer;
    }

    /** Accepted bets return the generated confirmation envelope. */
    @Test
    void returnsStrapiConfirmationForAcceptedBet() throws Exception {
        var quote = signer.issue(EVENT_DOCUMENT_ID, 44, 3, NOW.plusSeconds(900));
        mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "http-request-1")
                        .contentType("application/json")
                        .content("""
                                {"data":{"userId":"%s","eventDocumentId":"%s","driverNumber":44,
                                         "stakeEur":"12.50","quoteToken":"%s"}}
                                """.formatted(USER_ID, EVENT_DOCUMENT_ID, quote)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.documentId").isNotEmpty())
                .andExpect(jsonPath("$.data.acceptedOdds").value(3))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.balanceEur").value("87.50"))
                .andExpect(jsonPath("$.meta").isMap());
        org.junit.jupiter.api.Assertions.assertEquals(1,
                jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    /** Insufficient funds produce an error envelope without debiting the balance. */
    @Test
    void returnsInsufficientFundsEnvelopeWithoutDebiting() throws Exception {
        var quote = signer.issue(EVENT_DOCUMENT_ID, 44, 3, NOW.plusSeconds(900));
        mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "too-much")
                        .contentType("application/json")
                        .content("""
                                {"data":{"userId":"%s","eventDocumentId":"%s","driverNumber":44,
                                         "stakeEur":"100.01","quoteToken":"%s"}}
                                """.formatted(USER_ID, EVENT_DOCUMENT_ID, quote)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.error.status").value(422))
                .andExpect(jsonPath("$.error.name").value("UnprocessableEntityError"));
        org.junit.jupiter.api.Assertions.assertEquals(10_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
        org.junit.jupiter.api.Assertions.assertEquals(0,
                jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
    }

    /** An unknown user produces a not-found envelope. */
    @Test
    void returnsNotFoundEnvelopeForAnUnknownUser() throws Exception {
        var quote = signer.issue(EVENT_DOCUMENT_ID, 44, 3, NOW.plusSeconds(900));
        mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "unknown-user")
                        .contentType("application/json")
                        .content("""
                                {"data":{"userId":"%s","eventDocumentId":"%s","driverNumber":44,
                                         "stakeEur":"12.50","quoteToken":"%s"}}
                                """.formatted(UUID.randomUUID(), EVENT_DOCUMENT_ID, quote)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.error.status").value(404))
                .andExpect(jsonPath("$.error.name").value("NotFoundError"));
        org.junit.jupiter.api.Assertions.assertEquals(10_000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
    }

    /** Missing request fields produce a validation envelope. */
    @Test
    void returnsValidationEnvelopeForMissingRequestFields() throws Exception {
        mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "missing-fields")
                        .contentType("application/json")
                        .content("""
                                {"data":{"eventDocumentId":"%s","driverNumber":44,
                                         "stakeEur":"12.50","quoteToken":"token"}}
                                """.formatted(EVENT_DOCUMENT_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.error.status").value(400))
                .andExpect(jsonPath("$.error.name").value("ValidationError"));
    }
}
