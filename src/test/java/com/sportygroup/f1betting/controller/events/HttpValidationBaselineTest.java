package com.sportygroup.f1betting.controller.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.f1betting.controller.bet.BetExceptionHandler;
import com.sportygroup.f1betting.controller.bet.BetsController;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialFilter;
import com.sportygroup.f1betting.controller.outcome.OutcomeCredentialVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP compatibility examples that do not require persistence or a provider. */
class HttpValidationBaselineTest {
    /** Valid outcome credential used by the standalone HTTP fixture. */
    private static final String CREDENTIAL = "test-outcome-credential-that-is-at-least-thirty-two-bytes";
    /** Standalone MVC dispatcher configured with validation filters and handlers. */
    private MockMvc mvc;

    /** Configures the controllers, error handlers and filters without persistence. */
    @BeforeEach
    void setUp() {
        var mapper = new ObjectMapper().registerModule(new JsonNullableModule());
        mvc = MockMvcBuilders.standaloneSetup(new EventsController(null, null), new BetsController(null))
                .setControllerAdvice(new CatalogExceptionHandler(), new OutcomeExceptionHandler(),
                        new BetExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .addFilters(new CatalogQueryValidationFilter(mapper),
                        new OutcomeCredentialFilter(new OutcomeCredentialVerifier(CREDENTIAL), mapper))
                .build();
    }

    /** An unsupported catalog parameter returns the exact validation envelope. */
    @Test
    void unsupportedParameterReturnsExactValidationEnvelope() throws Exception {
        mvc.perform(get("/api/events").param("filters[country][$contains]", "Belg"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Unsupported or repeated query parameter: filters[country][$contains]",
                        "details":{"parameter":"filters[country][$contains]"}}}
                        """, true));
    }

    /** A repeated supported parameter returns the exact validation envelope. */
    @Test
    void repeatedSupportedParameterReturnsExactValidationEnvelope() throws Exception {
        mvc.perform(get("/api/events").param("pagination[page]", "1", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Unsupported or repeated query parameter: pagination[page]",
                        "details":{"parameter":"pagination[page]"}}}
                        """, true));
    }

    /** Unsupported parameters are reported before invalid pagination. */
    @Test
    void unsupportedParameterPrecedesInvalidPagination() throws Exception {
        mvc.perform(get("/api/events").param("pagination[page]", "0").param("extra", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Unsupported or repeated query parameter: extra",
                        "details":{"parameter":"extra"}}}
                        """, true));
    }

    /** Page validation takes precedence over page-size and year validation. */
    @Test
    void pageValidationPrecedesPageSizeAndYearValidation() throws Exception {
        mvc.perform(get("/api/events").param("pagination[page]", "0")
                        .param("pagination[pageSize]", "21").param("filters[year][$eq]", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"page must be at least 1","details":{}}}
                        """, true));
    }

    /** Page-size validation takes precedence over year validation. */
    @Test
    void pageSizeValidationPrecedesYearValidation() throws Exception {
        mvc.perform(get("/api/events").param("pagination[pageSize]", "21")
                        .param("filters[year][$eq]", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"pageSize must be between 1 and 20","details":{}}}
                        """, true));
    }

    /** A nonpositive year returns the expected validation envelope. */
    @Test
    void yearValidationReturnsExactEnvelope() throws Exception {
        mvc.perform(get("/api/events").param("filters[year][$eq]", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"year must be positive","details":{}}}
                        """, true));
    }

    /** A nonnumeric page returns the expected conversion error envelope. */
    @Test
    void nonNumericPageReturnsValidationEnvelope() throws Exception {
        mvc.perform(get("/api/events").param("pagination[page]", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"For input string: \\"not-a-number\\"","details":{}}}
                        """, true));
    }

    /** Missing credentials are rejected before parsing the outcome body or event ID. */
    @Test
    void missingCredentialPrecedesInvalidOutcomeBodyAndEventId() throws Exception {
        mvc.perform(put("/api/events/not-a-uuid/outcome").contentType("application/json")
                        .content("{invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":401,"name":"UnauthorizedError",
                        "message":"A valid trusted outcome credential is required","details":{}}}
                        """, true));
    }

    /** Invalid credentials are rejected before parsing an invalid outcome body. */
    @Test
    void invalidCredentialPrecedesInvalidOutcomeBody() throws Exception {
        mvc.perform(put("/api/events/not-a-uuid/outcome").header("X-Outcome-Credential", "wrong")
                        .contentType("application/json").content("{invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":401,"name":"UnauthorizedError",
                        "message":"A valid trusted outcome credential is required","details":{}}}
                        """, true));
    }

    /** Outcome body bean validation precedes parsing the event identifier. */
    @Test
    void outcomeBeanValidationPrecedesEventIdParsing() throws Exception {
        mvc.perform(put("/api/events/not-a-uuid/outcome").header("X-Outcome-Credential", CREDENTIAL)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(""));
    }

    /** Malformed bet JSON returns the expected validation envelope. */
    @Test
    void malformedBetBodyReturnsExactValidationEnvelope() throws Exception {
        mvc.perform(post("/api/bets").header("Idempotency-Key", "baseline")
                        .contentType("application/json").content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Request body is invalid","details":{}}}
                        """, true));
    }

    /** Missing bet data returns the expected validation envelope. */
    @Test
    void missingBetDataReturnsExactValidationEnvelope() throws Exception {
        mvc.perform(post("/api/bets").header("Idempotency-Key", "baseline")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Request body is invalid","details":{}}}
                        """, true));
    }

    /** A malformed user ID is reported before a malformed event ID. */
    @Test
    void malformedUserIdPrecedesMalformedEventId() throws Exception {
        mvc.perform(post("/api/bets").header("Idempotency-Key", "baseline")
                        .contentType("application/json").content("""
                                {"data":{"userId":"bad-user","eventDocumentId":"bad-event",
                                "driverNumber":44,"stakeEur":"1.00","quoteToken":"token"}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"data":null,"error":{"status":400,"name":"ValidationError",
                        "message":"Invalid UUID string: bad-user","details":{}}}
                        """, true));
    }
}
