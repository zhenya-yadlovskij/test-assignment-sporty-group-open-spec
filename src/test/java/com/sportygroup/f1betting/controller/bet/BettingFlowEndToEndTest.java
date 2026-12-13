package com.sportygroup.f1betting.controller.bet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sportygroup.f1betting.controller.events.CatalogExceptionHandler;
import com.sportygroup.f1betting.controller.events.CatalogQueryValidationFilter;
import com.sportygroup.f1betting.controller.events.EventsController;
import com.sportygroup.f1betting.controller.events.OutcomeExceptionHandler;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialFilter;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialVerifier;
import com.sportygroup.f1betting.repository.bet.JdbcBetPlacementRepository;
import com.sportygroup.f1betting.repository.catalog.JdbcEventCatalog;
import com.sportygroup.f1betting.repository.outcome.JdbcOutcomeRepository;
import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.service.bet.BetPlacementValidator;
import com.sportygroup.f1betting.service.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.service.outcome.OutcomeService;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.service.provider.ProviderSession;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
class BettingFlowEndToEndTest {
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    private static final String SIGNING_SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    private static final String OUTCOME_CREDENTIAL =
            "test-outcome-credential-that-is-at-least-thirty-two-bytes";
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private MockMvc mvc;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("TRUNCATE outcomes, bets, event_participants, events CASCADE");
        jdbc.update("UPDATE user_balances SET balance_cents = 10000 WHERE user_id = ?", USER_ID);

        var provider = fixtureProvider();
        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var catalog = new CatalogDiscovery(provider, "fixture", new JdbcEventCatalog(dataSource),
                clock, (IntSupplier) () -> 1, SIGNING_SECRET);
        var outcomeService = new OutcomeService(new JdbcOutcomeRepository(dataSource), clock,
                new DataSourceTransactionManager(dataSource));
        var betRepository = new JdbcBetPlacementRepository(dataSource);
        var betValidator = new BetPlacementValidator(betRepository, clock, SIGNING_SECRET);
        var betService = new BetPlacementService(betRepository, betValidator,
                new DataSourceTransactionManager(dataSource));

        mapper = new ObjectMapper().registerModule(new JsonNullableModule()).registerModule(new JavaTimeModule());
        var credentialVerifier = new OutcomeCredentialVerifier(OUTCOME_CREDENTIAL);
        mvc = MockMvcBuilders.standaloneSetup(new EventsController(catalog, outcomeService),
                        new BetsController(betService))
                .setControllerAdvice(new CatalogExceptionHandler(), new OutcomeExceptionHandler(),
                        new BetExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .addFilters(new CatalogQueryValidationFilter(mapper))
                .addFilters(new OutcomeCredentialFilter(credentialVerifier, mapper))
                .build();
    }

    @Test
    void catalogsPlacesAndSettlesWithDocumentIdAndIdempotentRetries() throws Exception {
        mvc.perform(get("/api/events?filters%5Bunsupported%5D=value"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.error.status").value(400))
                .andExpect(jsonPath("$.error.name").value("ValidationError"))
                .andExpect(jsonPath("$.error.details.parameter").value("filters%5Bunsupported%5D"));

        MvcResult catalogResult = mvc.perform(get(URI.create("/api/events"
                        + "?filters%5BsessionType%5D%5B%24eqi%5D=Race"
                        + "&filters%5Byear%5D%5B%24eq%5D=2025"
                        + "&filters%5Bcountry%5D%5B%24eqi%5D=Testland"
                        + "&pagination%5Bpage%5D=1&pagination%5BpageSize%5D=1"))
                .with(decodedQueryParameters()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.meta.pagination.page").value(1))
                .andExpect(jsonPath("$.meta.pagination.pageSize").value(1))
                .andExpect(jsonPath("$.meta.pagination.pageCount").value(2))
                .andExpect(jsonPath("$.meta.pagination.total").value(2))
                .andReturn();

        JsonNode catalogBody = mapper.readTree(catalogResult.getResponse().getContentAsString());
        JsonNode event = catalogBody.path("data").get(0);
        String documentId = event.path("documentId").asText();
        assertEquals(documentId, UUID.fromString(documentId).toString());
        String quoteToken = event.path("driverMarket").get(0).path("quote").path("token").asText();
        assertEquals(44, event.path("driverMarket").get(0).path("driverNumber").asInt());

        String placeBetBody = """
                {"data":{"userId":"%s","eventDocumentId":"%s","driverNumber":44,
                         "stakeEur":"10.00","quoteToken":"%s"}}
                """.formatted(USER_ID, documentId, quoteToken);
        MvcResult firstPlacement = mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "fixture-flow-placement")
                        .contentType("application/json").content(placeBetBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.documentId").isNotEmpty())
                .andExpect(jsonPath("$.data.acceptedOdds").value(3))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.balanceEur").value("90.00"))
                .andExpect(jsonPath("$.meta").isMap())
                .andReturn();
        String placementBody = firstPlacement.getResponse().getContentAsString();
        mvc.perform(post("/api/bets")
                        .header("Idempotency-Key", "fixture-flow-placement")
                        .contentType("application/json").content(placeBetBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.documentId")
                        .value(mapper.readTree(placementBody).path("data").path("documentId").asText()))
                .andExpect(jsonPath("$.data.balanceEur").value("90.00"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
        assertEquals(9000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));

        String outcomePath = "/api/events/" + documentId + "/outcome";
        String outcomeBody = "{\"data\":{\"winningDriverNumber\":44}}";
        MvcResult firstSettlement = mvc.perform(put(outcomePath)
                        .header("X-Outcome-Credential", OUTCOME_CREDENTIAL)
                        .contentType("application/json").content(outcomeBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eventDocumentId").value(documentId))
                .andExpect(jsonPath("$.data.winningDriverNumber").value(44))
                .andExpect(jsonPath("$.data.wonBets").value(1))
                .andExpect(jsonPath("$.data.lostBets").value(0))
                .andExpect(jsonPath("$.data.totalCreditedEur").value("30.00"))
                .andReturn();
        String settlementBody = firstSettlement.getResponse().getContentAsString();
        MvcResult retrySettlement = mvc.perform(put(outcomePath)
                        .header("X-Outcome-Credential", OUTCOME_CREDENTIAL)
                        .contentType("application/json").content(outcomeBody))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(mapper.readTree(settlementBody).path("data"),
                mapper.readTree(retrySettlement.getResponse().getContentAsString()).path("data"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outcomes", Integer.class));
        assertEquals("won", jdbc.queryForObject("SELECT status FROM bets", String.class));
        assertEquals(12000, jdbc.queryForObject(
                "SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID));
    }

    private static F1EventProvider fixtureProvider() {
        var sessions = List.of(
                new ProviderSession("fixture-race-1", "Race", "Fixture Grand Prix", 2025, "Testland",
                        Instant.parse("2024-12-30T10:00:00Z"), Instant.parse("2024-12-30T12:00:00Z"), false),
                new ProviderSession("fixture-race-2", "Race", "Fixture Grand Prix 2", 2025, "Testland",
                        Instant.parse("2024-12-31T10:00:00Z"), Instant.parse("2024-12-31T12:00:00Z"), false));
        return new F1EventProvider() {
            @Override
            public List<ProviderSession> findSessions() {
                return sessions;
            }

            @Override
            public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                return List.of(new ProviderParticipant(44, "Fixture Driver"));
            }
        };
    }

    private static RequestPostProcessor decodedQueryParameters() {
        return request -> {
            var query = request.getQueryString();
            if (query == null || !query.contains("%5B") || !query.contains("%5D")) {
                throw new AssertionError("Bracketed catalog query must be URL encoded");
            }
            // MockHttpServletRequest does not apply the servlet container's query decoding.
            request.setQueryString(null);
            request.setParameters(parseQuery(query));
            return request;
        };
    }

    private static Map<String, String[]> parseQuery(String query) {
        var parameters = new LinkedHashMap<String, String[]>();
        if (query == null || query.isEmpty()) {
            return parameters;
        }
        for (String pair : query.split("&")) {
            var parts = pair.split("=", 2);
            var name = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            var value = parts.length == 1 ? "" : URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            parameters.merge(name, new String[]{value}, (previous, next) -> {
                var combined = java.util.Arrays.copyOf(previous, previous.length + 1);
                combined[previous.length] = next[0];
                return combined;
            });
        }
        return parameters;
    }
}
