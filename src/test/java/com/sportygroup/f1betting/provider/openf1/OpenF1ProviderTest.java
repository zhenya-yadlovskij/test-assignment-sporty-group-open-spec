package com.sportygroup.f1betting.provider.openf1;

import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.exceptions.provider.ProviderFailureException;
import com.sportygroup.f1betting.exceptions.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.service.provider.ProviderSettings;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises OpenF1 response mapping, request limits and failures over local HTTP. */
class OpenF1ProviderTest {
    /** Local upstream server owned by the current test. */
    private HttpServer server;

    /** Stops the upstream fixture after each test. */
    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** Session and driver JSON fields map to normalized provider values. */
    @Test
    void mapsSessionAndParticipantFields() throws Exception {
        server = serverWithFixtures();
        F1EventProvider provider = provider(settings(20, Duration.ofMinutes(1), Duration.ofSeconds(2)));

        var sessions = provider.findSessions();
        var drivers = provider.findParticipants("9158");

        assertEquals(2, sessions.size());
        var session = sessions.getFirst();
        assertEquals("9158", session.providerSessionKey());
        assertEquals("Qualifying", session.sessionType());
        assertEquals("Sprint Qualifying", session.sessionName());
        assertEquals(2023, session.year());
        assertEquals("Belgium", session.country());
        assertEquals("2023-07-28T15:00:00Z", session.startsAt().toString());
        assertEquals("2023-07-28T16:00:00Z", session.endsAt().toString());
        assertFalse(session.cancelled());
        assertTrue(sessions.get(1).cancelled());
        assertEquals(2, drivers.size());
        assertEquals(1, drivers.getFirst().number());
        assertEquals("Max Verstappen", drivers.getFirst().fullName());
        assertEquals(44, drivers.get(1).number());
        assertEquals("Lewis Hamilton", drivers.get(1).fullName());
    }

    /** A successful empty driver response is returned as an empty roster. */
    @Test
    void successfulEmptyRosterIsNotAnUpstreamFailure() throws Exception {
        server = serverFor("/drivers", 200, "[]");

        var drivers = provider(settings(10, Duration.ofMinutes(1), Duration.ofSeconds(2)))
                .findParticipants("9158");

        assertEquals(0, drivers.size());
    }

    /** An upstream HTTP error becomes a provider failure. */
    @Test
    void upstreamFailureIsReportedAsProviderFailure() throws Exception {
        server = serverFor("/sessions", 503, "{\"detail\":\"unavailable\"}");
        var provider = provider(settings(10, Duration.ofMinutes(1), Duration.ofSeconds(2)));

        assertThrows(ProviderFailureException.class, provider::findSessions);
    }

    /** Requests beyond the configured window budget are rejected. */
    @Test
    void requestBudgetRejectsRequestsAboveConfiguredLimit() throws Exception {
        server = serverWithFixtures();
        var provider = provider(settings(1, Duration.ofMinutes(1), Duration.ofSeconds(2)));
        provider.findSessions();

        assertThrows(ProviderRequestBudgetExceededException.class, provider::findSessions);
    }

    /** A slow upstream response exceeding the configured timeout fails. */
    @Test
    void configuredTimeoutAppliesToUpstreamRequests() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sessions", exchange -> {
            try {
                Thread.sleep(250);
                respond(exchange, 200, "[]");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        var provider = provider(settings(10, Duration.ofMinutes(1), Duration.ofMillis(50)));

        assertThrows(ProviderFailureException.class, provider::findSessions);
    }

    /** Creates a provider targeting the local server with the supplied limits. */
    private F1EventProvider provider(ProviderSettings settings) {
        return new OpenF1EventProvider(new ProviderSettings(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
                settings.maxRequests(), settings.requestWindow(), settings.timeout()));
    }

    /** Builds provider limits to be reused with the local server address. */
    private ProviderSettings settings(int budget, Duration window, Duration timeout) {
        return new ProviderSettings(URI.create("http://127.0.0.1:1"), budget, window, timeout);
    }

    /** Starts a server exposing the session and driver JSON fixtures. */
    private HttpServer serverWithFixtures() throws IOException {
        var sessions = fixture("/openf1/sessions.json");
        var drivers = fixture("/openf1/drivers.json");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sessions", exchange -> {
            respond(exchange, 200, sessions);
        });
        server.createContext("/drivers", exchange -> {
            respond(exchange, 200, drivers);
        });
        server.start();
        return server;
    }

    /** Starts a server returning a fixed response for one path. */
    private HttpServer serverFor(String path, int status, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> respond(exchange, status, body));
        server.start();
        return server;
    }

    /** Loads a UTF-8 test resource or reports a missing fixture. */
    private static String fixture(String path) throws IOException {
        try (var stream = OpenF1ProviderTest.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Missing fixture " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Writes a JSON response with the supplied status and body. */
    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
