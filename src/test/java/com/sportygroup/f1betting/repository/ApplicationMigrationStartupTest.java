package com.sportygroup.f1betting.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Verifies startup migrations and HTTP validation in the running application. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "F1_QUOTES_SIGNING_SECRET=12345678901234567890123456789012",
    "F1_OUTCOME_CREDENTIAL=12345678901234567890123456789012"
})
class ApplicationMigrationStartupTest {
  /** PostgreSQL backing the application context. */
  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  /** Points the application data source at the test container. */
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry properties) {
    properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    properties.add("spring.datasource.username", POSTGRES::getUsername);
    properties.add("spring.datasource.password", POSTGRES::getPassword);
  }

  /** Reads the Flyway migration history. */
  @Autowired JdbcTemplate jdbc;
  /** Port of the running application HTTP server. */
  @LocalServerPort int port;

  /** Both expected migrations are applied during startup. */
  @Test
  void runsDatabaseMigrationsOnStartup() {
    assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class));
  }

  /** A nonnumeric page retains the expected HTTP error envelope. */
  @Test
  void validationResponseKeepsItsHttpEnvelope() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5Bpage%5D=abc")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"For input string: \\\"abc\\\"\",\"details\":{}}}", response.body());
  }

  /** A nonpositive page returns the expected validation response. */
  @Test
  void invalidPageReturnsValidationEnvelope() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5Bpage%5D=0")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"page must be at least 1\",\"details\":{}}}", response.body());
  }

  /** An oversized page returns the expected validation response. */
  @Test
  void invalidPageSizeReturnsValidationEnvelope() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5BpageSize%5D=21")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"pageSize must be between 1 and 20\",\"details\":{}}}", response.body());
  }

  /** Nonpositive years return the expected validation response. */
  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void nonPositiveYearReturnsValidationEnvelope(int year) throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?filters%5Byear%5D%5B%24eq%5D=" + year)).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"year must be positive\",\"details\":{}}}", response.body());
  }

  /** Page validation precedes invalid page-size and year values. */
  @Test
  void invalidPagePrecedesOtherInvalidNumbers() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5Bpage%5D=0&pagination%5BpageSize%5D=21&filters%5Byear%5D%5B%24eq%5D=0"))
        .GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"page must be at least 1\",\"details\":{}}}", response.body());
  }

  /** Page-size validation precedes an invalid year. */
  @Test
  void invalidPageSizePrecedesInvalidYear() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5BpageSize%5D=21&filters%5Byear%5D%5B%24eq%5D=0"))
        .GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"pageSize must be between 1 and 20\",\"details\":{}}}", response.body());
  }

  /** Unsupported parameters are reported before page validation. */
  @Test
  void unsupportedParameterPrecedesInvalidPage() throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
        + "/api/events?pagination%5Bpage%5D=0&extra=x")).GET().build();
    var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(400, response.statusCode());
    assertEquals("{\"data\":null,\"error\":{\"status\":400,\"name\":\"ValidationError\","
        + "\"message\":\"Unsupported or repeated query parameter: extra\",\"details\":{\"parameter\":\"extra\"}}}",
        response.body());
  }
}
