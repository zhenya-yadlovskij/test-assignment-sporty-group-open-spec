package com.sportygroup.f1betting.controller.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises positive historical years and validation precedence in the running application. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "F1_QUOTES_SIGNING_SECRET=12345678901234567890123456789012",
    "F1_OUTCOME_CREDENTIAL=12345678901234567890123456789012"
})
class PositiveYearApplicationTest {
  /** PostgreSQL backing the application context. */
  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
  /** Configurable status returned by the local provider fixture. */
  static final AtomicInteger PROVIDER_STATUS = new AtomicInteger(200);
  /** Local provider server used by the running application. */
  static final HttpServer PROVIDER = provider();

  /** Starts an empty-session provider whose status can be changed by tests. */
  static HttpServer provider() {
    try {
      var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext("/sessions", exchange -> {
        byte[] response = "[]".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(PROVIDER_STATUS.get(), response.length);
        try (var body = exchange.getResponseBody()) {
          body.write(response);
        }
      });
      server.start();
      return server;
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Stops the shared provider server after the test class. */
  @AfterAll
  static void stopProvider() {
    PROVIDER.stop(0);
  }

  /** Connects the application to the fixture database and provider. */
  @DynamicPropertySource
  static void configuration(DynamicPropertyRegistry properties) {
    properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    properties.add("spring.datasource.username", POSTGRES::getUsername);
    properties.add("spring.datasource.password", POSTGRES::getPassword);
    properties.add("f1.provider.openf1.base-url", () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort());
  }

  /** Port of the running application server. */
  @LocalServerPort int port;

  /** Restores the provider's successful response before each test. */
  @BeforeEach
  void resetProvider() {
    PROVIDER_STATUS.set(200);
  }

  /** Positive years before 1950 return a catalog when the provider is available. */
  @ParameterizedTest
  @ValueSource(ints = {1, 1949})
  void positivePre1950YearReturnsCatalogWhenProviderIsAvailable(int year) throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?filters%5Byear%5D%5B%24eq%5D=" + year)).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(200, response.statusCode());
    assertEquals("{\"data\":[],\"meta\":{\"pagination\":{\"page\":1,\"pageSize\":10,"
        + "\"pageCount\":0,\"total\":0}}}", response.body());
  }

  /** A historical-year request still reports provider unavailability. */
  @Test
  void pre1950YearReportsProviderUnavailability() throws Exception {
    PROVIDER_STATUS.set(503);
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?filters%5Byear%5D%5B%24eq%5D=1949")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(503, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":503,\"name\":\"ServiceUnavailableError\","
        + "\"message\":\"Required provider data is temporarily unavailable\","
        + "\"details\":{\"retryable\":true}}}", response.body());
  }

  /** The proxied controller reports page errors before page-size and year errors. */
  @Test
  void proxiedControllerSelectsPageErrorBeforePageSizeAndYear() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5Bpage%5D=0&pagination%5BpageSize%5D=21"
        + "&filters%5Byear%5D%5B%24eq%5D=0")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"page must be at least 1\",\"details\":{}}}", response.body());
  }

  /** The proxied controller reports page-size errors before year errors. */
  @Test
  void proxiedControllerSelectsPageSizeErrorBeforeYear() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5BpageSize%5D=21&filters%5Byear%5D%5B%24eq%5D=0"))
        .GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"pageSize must be between 1 and 20\",\"details\":{}}}", response.body());
  }

  /** Unauthorized outcome requests are rejected before their malformed body is parsed. */
  @Test
  void applicationRejectsUnauthorizedOutcomeBeforeParsingBody() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events/not-a-uuid/outcome"))
        .header("Content-Type", "application/json")
        .PUT(HttpRequest.BodyPublishers.ofString("{invalid")).build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(401, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":401,\"name\":\"UnauthorizedError\","
        + "\"message\":\"A valid trusted outcome credential is required\",\"details\":{}}}", response.body());
  }
}
