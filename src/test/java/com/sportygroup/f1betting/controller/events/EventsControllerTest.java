package com.sportygroup.f1betting.controller.events;

import com.sportygroup.f1betting.repository.catalog.JdbcEventCatalog;
import com.sportygroup.f1betting.repository.outcome.JdbcOutcomeRepository;
import com.sportygroup.f1betting.service.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.service.outcome.OutcomeService;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.service.provider.ProviderFailureException;
import com.sportygroup.f1betting.service.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.service.provider.ProviderSession;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialFilter;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialVerifier;
import org.flywaydb.core.Flyway;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.IntSupplier;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
class EventsControllerTest {
    private static final String OUTCOME_CREDENTIAL =
            "test-outcome-credential-that-is-at-least-thirty-two-bytes";
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    private DriverManagerDataSource dataSource;

    @BeforeEach
    void migrateDatabase() {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        new org.springframework.jdbc.core.JdbcTemplate(dataSource).update(
                "TRUNCATE outcomes, bets, event_participants, events CASCADE");
    }

    @Test
    void rejectsUnsupportedFilterUsingStrapiValidationEnvelope() throws Exception {
        var mvc = mvc(providerWithSessions(List.of()));

        mvc.perform(get("/api/events").param("filters[country][$contains]", "Belg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.status").value(400))
                .andExpect(jsonPath("$.error.name").value("ValidationError"))
                .andExpect(jsonPath("$.error.message").isNotEmpty())
                .andExpect(jsonPath("$.error.details").isMap());
    }

    @Test
    void catalogResponseDisablesCaching() throws Exception {
        mvc(providerWithSessions(List.of())).perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void mapsProviderFailureToRetryableDependencyEnvelope() throws Exception {
        var provider = new F1EventProvider() {
            @Override
            public List<ProviderSession> findSessions() {
                throw new ProviderFailureException("OpenF1 is unavailable");
            }

            @Override
            public List<com.sportygroup.f1betting.service.provider.ProviderParticipant> findParticipants(
                    String providerSessionKey) {
                throw new AssertionError("No roster should be requested");
            }
        };

        mvc(provider).perform(get("/api/events"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.status").value(503))
                .andExpect(jsonPath("$.error.name").value("ServiceUnavailableError"))
                .andExpect(jsonPath("$.error.message").isNotEmpty())
                .andExpect(jsonPath("$.error.details.retryable").value(true));
    }

    @Test
    void mapsProviderRequestBudgetExhaustionToRetryableDependencyEnvelope() throws Exception {
        var provider = new F1EventProvider() {
            @Override
            public List<ProviderSession> findSessions() {
                throw new ProviderRequestBudgetExceededException();
            }

            @Override
            public List<com.sportygroup.f1betting.service.provider.ProviderParticipant> findParticipants(
                    String providerSessionKey) {
                throw new AssertionError("No roster should be requested");
            }
        };

        mvc(provider).perform(get("/api/events"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.status").value(503))
                .andExpect(jsonPath("$.error.name").value("ServiceUnavailableError"))
                .andExpect(jsonPath("$.error.message").isNotEmpty())
                .andExpect(jsonPath("$.error.details.retryable").value(true));
    }

    @Test
    void rejectsOutcomeRequestsWithoutTrustedCredential() throws Exception {
        mvc(providerWithSessions(List.of()))
                .perform(put("/api/events/{documentId}/outcome", java.util.UUID.randomUUID())
                        .contentType("application/json")
                        .content("""
                                {"data":{"winningDriverNumber":1}}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.status").value(401))
                .andExpect(jsonPath("$.error.name").value("UnauthorizedError"));
    }

    @Test
    void recordsOutcomeThroughGeneratedEventsInterface() throws Exception {
        var documentId = java.util.UUID.randomUUID();
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.update("""
                INSERT INTO events (document_id, provider_namespace, provider_session_key,
                                    session_type, season_year, country, ends_at)
                VALUES (?, 'test', 'outcome-race', 'Race', 2025, 'Testland', ?)
                """, documentId, java.sql.Timestamp.from(Instant.parse("2024-12-31T23:59:59Z")));
        jdbc.update("""
                INSERT INTO event_participants (event_id, driver_number, full_name)
                SELECT id, 1, 'Winner' FROM events WHERE document_id = ?
                """, documentId);

        mvc(providerWithSessions(List.of()))
                .perform(put("/api/events/{documentId}/outcome", documentId)
                        .header("X-Outcome-Credential", OUTCOME_CREDENTIAL)
                        .contentType("application/json")
                        .content("""
                                {"data":{"winningDriverNumber":1}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eventDocumentId").value(documentId.toString()))
                .andExpect(jsonPath("$.data.winningDriverNumber").value(1))
                .andExpect(jsonPath("$.data.wonBets").value(0))
                .andExpect(jsonPath("$.data.lostBets").value(0))
                .andExpect(jsonPath("$.data.totalCreditedEur").value("0.00"))
                .andExpect(jsonPath("$.meta").isMap());
    }

    private MockMvc mvc(F1EventProvider provider) {
        var discovery = new CatalogDiscovery(provider, "test", new JdbcEventCatalog(dataSource),
                Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC), (IntSupplier) () -> 0,
                "test-secret-that-is-at-least-thirty-two-bytes-long");
        var outcomeService = new OutcomeService(new JdbcOutcomeRepository(dataSource),
                Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC),
                new DataSourceTransactionManager(dataSource));
        var objectMapper = new ObjectMapper().registerModule(new JsonNullableModule());
        var credentialVerifier = new OutcomeCredentialVerifier(OUTCOME_CREDENTIAL);
        return MockMvcBuilders.standaloneSetup(new EventsController(discovery, outcomeService))
                .setControllerAdvice(new CatalogExceptionHandler(), new OutcomeExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .addFilters(new CatalogQueryValidationFilter(objectMapper))
                .addFilters(new OutcomeCredentialFilter(credentialVerifier, objectMapper))
                .build();
    }

    private static F1EventProvider providerWithSessions(List<ProviderSession> sessions) {
        return new F1EventProvider() {
            @Override
            public List<ProviderSession> findSessions() {
                return sessions;
            }

            @Override
            public List<com.sportygroup.f1betting.service.provider.ProviderParticipant> findParticipants(
                    String providerSessionKey) {
                return List.of();
            }
        };
    }
}
