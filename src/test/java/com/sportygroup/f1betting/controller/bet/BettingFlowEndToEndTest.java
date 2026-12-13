package com.sportygroup.f1betting.controller.bet;

import com.sportygroup.f1betting.service.outcome.OutcomeServiceImpl;
import com.sportygroup.f1betting.service.catalog.CatalogDiscoveryImpl;
import com.sportygroup.f1betting.service.bet.BetPlacementServiceImpl;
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
import com.sportygroup.f1betting.utils.validator.BetPlacementValidator;
import com.sportygroup.f1betting.utils.validator.TestValidatorFactory;
import com.sportygroup.f1betting.service.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.service.outcome.OutcomeService;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.service.provider.ProviderSession;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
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
import java.time.ZoneId;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises catalog, placement and settlement flows through MVC and PostgreSQL. */
@Testcontainers
class BettingFlowEndToEndTest {
    /** Standalone outcome service whose validator factory requires cleanup. */
    private OutcomeServiceImpl closeableOutcomeService;

    /** Closes the outcome service created for the current test. */
    @AfterEach
    void closeOutcomeService() {
        if (closeableOutcomeService != null) {
            closeableOutcomeService.close();
        }
    }
    /** Seeded user whose bets and balance are checked. */
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    /** Initial clock instant for catalog and placement. */
    private static final Instant NOW = Instant.parse("2025-01-01T00:00:00Z");
    /** Fixture secret used to sign catalog quotes. */
    private static final String SIGNING_SECRET = "test-secret-that-is-at-least-thirty-two-bytes-long";
    /** Trusted credential for fixture outcome requests. */
    private static final String OUTCOME_CREDENTIAL =
            "test-outcome-credential-that-is-at-least-thirty-two-bytes";
    /** PostgreSQL backing the end-to-end fixture. */
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    /** JDBC access for fixture setup and balance assertions. */
    private JdbcTemplate jdbc;
    /** MVC dispatcher containing catalog, bet and outcome endpoints. */
    private MockMvc mvc;
    /** Mapper used to inspect JSON responses. */
    private ObjectMapper mapper;
    /** Mutable instant used by the fixture clock. */
    private AtomicReference<Instant> currentTime;

    /** Migrates and populates the database and assembles the HTTP flow. */
    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("TRUNCATE outcomes, bets, event_participants, events CASCADE");
        jdbc.update("UPDATE user_balances SET balance_cents = 10000 WHERE user_id = ?", USER_ID);

        var provider = fixtureProvider();
        currentTime = new AtomicReference<>(NOW);
        var clock = new Clock() {
            /** Reports UTC as the fixture clock's zone. */
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            /** Returns a fixed clock in the requested zone at the current fixture instant. */
            @Override
            public Clock withZone(ZoneId zone) {
                return Clock.fixed(instant(), zone);
            }

            /** Returns the current mutable fixture instant. */
            @Override
            public Instant instant() {
                return currentTime.get();
            }
        };
        var catalog = new CatalogDiscoveryImpl(provider, "fixture", new JdbcEventCatalog(dataSource),
                clock, (IntSupplier) () -> 1, SIGNING_SECRET);
        var outcomeService = new OutcomeServiceImpl(new JdbcOutcomeRepository(dataSource), clock,
                new DataSourceTransactionManager(dataSource));
        closeableOutcomeService = outcomeService;
        var betRepository = new JdbcBetPlacementRepository(dataSource);
        var betValidator = new BetPlacementValidator(betRepository, clock, SIGNING_SECRET,
                TestValidatorFactory.forRepository(betRepository));
        var betService = new BetPlacementServiceImpl(betRepository, betValidator,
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

    /** Catalog selection, placement and settlement preserve public IDs and idempotent retries. */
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

    /** Replaying a settled placement after quote expiry returns the original confirmation. */
    @Test
    void replayAfterSettlementAndQuoteExpiryReturnsOriginalConfirmationWithoutAnotherDebit() throws Exception {
        JsonNode event = catalogEvent();
        String body = betBody(event, 44, "10.00");
        String original = place("replay-after-settlement", body).getResponse().getContentAsString();
        mvc.perform(put("/api/events/" + event.path("documentId").asText() + "/outcome")
                        .header("X-Outcome-Credential", OUTCOME_CREDENTIAL)
                        .contentType("application/json").content("{\"data\":{\"winningDriverNumber\":44}}"))
                .andExpect(status().isOk());
        currentTime.set(NOW.plusSeconds(86400));

        MvcResult replay = place("replay-after-settlement", body);
        assertEquals(201, replay.getResponse().getStatus());
        assertEquals(mapper.readTree(original).path("data"),
                mapper.readTree(replay.getResponse().getContentAsString()).path("data"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
        assertEquals(12000L, balance());
    }

    /** Concurrent bets on different events cannot spend the same balance twice. */
    @Test
    void concurrentBetsCannotSpendTheSameBalanceTwice() throws Exception {
        JsonNode events = catalogEvents();
        String firstBody = betBody(events.get(0), 44, "80.00");
        String secondBody = betBody(events.get(1), 44, "80.00");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> { start.await(); return place("concurrent-1", firstBody); });
            var second = executor.submit(() -> { start.await(); return place("concurrent-2", secondBody); });
            start.countDown();
            var statuses = List.of(first.get(15, TimeUnit.SECONDS).getResponse().getStatus(),
                    second.get(15, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(1, statuses.stream().filter(s -> s == 201).count());
            assertEquals(1, statuses.stream().filter(s -> s == 422).count());
        }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
        assertEquals(2000L, balance());
    }

    /** A losing bet is marked lost without crediting the user. */
    @Test
    void settlementMarksLosingBetWithoutCreditingBalance() throws Exception {
        JsonNode event = catalogEvent();
        assertEquals(201, place("losing-bet", betBody(event, 55, "10.00")).getResponse().getStatus());
        mvc.perform(put("/api/events/" + event.path("documentId").asText() + "/outcome")
                        .header("X-Outcome-Credential", OUTCOME_CREDENTIAL)
                        .contentType("application/json").content("{\"data\":{\"winningDriverNumber\":44}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lostBets").value(1))
                .andExpect(jsonPath("$.data.totalCreditedEur").value("0.00"));
        assertEquals("lost", jdbc.queryForObject("SELECT status FROM bets", String.class));
        assertEquals(9000L, balance());
    }

    /** Placement waits for an existing event row lock before writing the bet. */
    @Test
    void placementWaitsForLockedEventBeforeWritingBet() throws Exception {
        JsonNode event = catalogEvent();
        try (var connection = jdbc.getDataSource().getConnection();
             var executor = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT id FROM events WHERE document_id = ? FOR UPDATE")) {
                lock.setObject(1, UUID.fromString(event.path("documentId").asText()));
                lock.executeQuery().close();
                var started = new CountDownLatch(1);
                var placement = executor.submit(() -> {
                    started.countDown();
                    return place("locked-event", betBody(event, 44, "10.00"));
                });
                started.await();
                try {
                    assertThrows(TimeoutException.class, () -> placement.get(500, TimeUnit.MILLISECONDS));
                    assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
                } finally {
                    connection.commit();
                }
                assertEquals(201, placement.get(15, TimeUnit.SECONDS).getResponse().getStatus());
            }
        }
    }

    /** Concurrent requests on different events with the same key create only one bet. */
    @Test
    void concurrentDifferentEventsUsingSameKeyCreateOnlyOneBet() throws Exception {
        JsonNode events = catalogEvents();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return place("shared-key", betBody(events.get(0), 44, "10.00"));
            });
            var second = executor.submit(() -> {
                start.await();
                return place("shared-key", betBody(events.get(1), 44, "10.00"));
            });
            start.countDown();
            var statuses = List.of(first.get(15, TimeUnit.SECONDS).getResponse().getStatus(),
                    second.get(15, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(1, statuses.stream().filter(s -> s == 201).count());
            assertEquals(1, statuses.stream().filter(s -> s == 409).count());
        }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bets", Integer.class));
        assertEquals(9000L, balance());
    }

    /** Retrieves the first event from the catalog response. */
    private JsonNode catalogEvent() throws Exception {
        return catalogEvents().get(0);
    }

    /** Retrieves the catalog response's event array. */
    private JsonNode catalogEvents() throws Exception {
        var result = mvc.perform(get("/api/events")).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    /** Builds a bet request using the chosen driver's quote from the catalog event. */
    private String betBody(JsonNode event, int driver, String stake) {
        String token = "";
        for (JsonNode market : event.path("driverMarket")) {
            if (market.path("driverNumber").asInt() == driver) {
                token = market.path("quote").path("token").asText();
            }
        }
        return """
                {"data":{"userId":"%s","eventDocumentId":"%s","driverNumber":%d,
                         "stakeEur":"%s","quoteToken":"%s"}}
                """.formatted(USER_ID, event.path("documentId").asText(), driver, stake, token);
    }

    /** Submits a bet request with the given idempotency key and JSON body. */
    private MvcResult place(String key, String body) throws Exception {
        return mvc.perform(post("/api/bets").header("Idempotency-Key", key)
                .contentType("application/json").content(body)).andReturn();
    }

    /** Reads the fixture user's current balance in cents. */
    private long balance() {
        return jdbc.queryForObject("SELECT balance_cents FROM user_balances WHERE user_id = ?", Long.class, USER_ID);
    }

    /** Creates a provider with two finished sessions and two drivers per session. */
    private static F1EventProvider fixtureProvider() {
        var sessions = List.of(
                new ProviderSession("fixture-race-1", "Race", "Fixture Grand Prix", 2025, "Testland",
                        Instant.parse("2024-12-30T10:00:00Z"), Instant.parse("2024-12-30T12:00:00Z"), false),
                new ProviderSession("fixture-race-2", "Race", "Fixture Grand Prix 2", 2025, "Testland",
                        Instant.parse("2024-12-31T10:00:00Z"), Instant.parse("2024-12-31T12:00:00Z"), false));
        return new F1EventProvider() {
            /** Returns the fixture sessions. */
            @Override
            public List<ProviderSession> findSessions() {
                return sessions;
            }

            /** Returns the fixture driver roster. */
            @Override
            public List<ProviderParticipant> findParticipants(String providerSessionKey) {
                return List.of(new ProviderParticipant(44, "Fixture Driver"),
                        new ProviderParticipant(55, "Other Driver"));
            }
        };
    }

    /** Emulates servlet query decoding for encoded bracketed catalog parameters in MockMvc. */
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

    /** Decodes a query string into parameter arrays, preserving repeated names. */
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
