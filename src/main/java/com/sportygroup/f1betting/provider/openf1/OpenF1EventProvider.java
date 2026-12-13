package com.sportygroup.f1betting.provider.openf1;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sportygroup.f1betting.service.provider.F1EventProvider;
import com.sportygroup.f1betting.exceptions.provider.ProviderFailureException;
import com.sportygroup.f1betting.service.provider.ProviderParticipant;
import com.sportygroup.f1betting.exceptions.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.service.provider.ProviderSession;
import com.sportygroup.f1betting.service.provider.ProviderSettings;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.core.ParameterizedTypeReference;

import java.net.http.HttpClient;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

/** Retrieves and normalizes sessions and drivers from the OpenF1 API. */
@Component
@EnableConfigurationProperties(ProviderSettings.class)
public class OpenF1EventProvider implements F1EventProvider {
    /** HTTP client configured for the OpenF1 endpoint. */
    private final RestClient client;
    /** Endpoint, timeout and request budget settings. */
    private final ProviderSettings settings;
    /** Monotonic start time of the current request window. */
    private long windowStartedAt;
    /** Number of requests consumed in the current window. */
    private int requestsInWindow;

    /** Configures the HTTP client from the provider settings. */
    public OpenF1EventProvider(ProviderSettings settings) {
        this.settings = settings;
        var httpClient = HttpClient.newBuilder().connectTimeout(settings.timeout()).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(settings.timeout());
        this.client = RestClient.builder()
                .baseUrl(settings.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();
    }

    /** Retrieves and normalizes provider sessions. */
    @Override
    public List<ProviderSession> findSessions() {
        return get("/sessions", new ParameterizedTypeReference<List<OpenF1Session>>() {})
                .stream().map(OpenF1EventProvider::normalize).toList();
    }

    /** Retrieves and normalizes drivers for a numeric session key. */
    @Override
    public List<ProviderParticipant> findParticipants(String providerSessionKey) {
        if (providerSessionKey == null || !providerSessionKey.matches("[0-9]+")) {
            throw new IllegalArgumentException("Provider session key must be numeric");
        }
        return get("/drivers?session_key={sessionKey}",
                new ParameterizedTypeReference<List<OpenF1Driver>>() {}, providerSessionKey)
                .stream().map(OpenF1EventProvider::normalize).toList();
    }

    /** Consumes request budget and fetches a typed response, translating client failures. */
    private <T> T get(String path, ParameterizedTypeReference<T> responseType, Object... uriVariables) {
        consumeRequestBudget();
        try {
            return client.get().uri(path, uriVariables).retrieve().body(responseType);
        } catch (RestClientException failure) {
            throw new ProviderFailureException("OpenF1 request failed", failure);
        }
    }

    /** Advances the request window when needed and rejects requests exceeding its budget. */
    private synchronized void consumeRequestBudget() {
        long now = System.nanoTime();
        if (windowStartedAt == 0 || now - windowStartedAt >= settings.requestWindow().toNanos()) {
            windowStartedAt = now;
            requestsInWindow = 0;
        }
        if (requestsInWindow >= settings.maxRequests()) {
            throw new ProviderRequestBudgetExceededException();
        }
        requestsInWindow++;
    }

    /** Converts a provider session into the application representation. */
    private static ProviderSession normalize(OpenF1Session session) {
        try {
            return new ProviderSession(
                    required(session.sessionKey(), "session_key").toString(),
                    required(session.sessionType(), "session_type"),
                    required(session.sessionName(), "session_name"),
                    required(session.year(), "year"),
                    required(session.countryName(), "country_name"),
                    OffsetDateTime.parse(required(session.dateStart(), "date_start")).toInstant(),
                    OffsetDateTime.parse(required(session.dateEnd(), "date_end")).toInstant(),
                    Boolean.TRUE.equals(session.cancelled()));
        } catch (RuntimeException invalid) {
            throw new ProviderFailureException("OpenF1 returned an invalid session", invalid);
        }
    }

    /** Converts a provider driver into the application participant representation. */
    private static ProviderParticipant normalize(OpenF1Driver driver) {
        try {
            return new ProviderParticipant(
                    required(driver.driverNumber(), "driver_number"),
                    required(driver.fullName(), "full_name"));
        } catch (RuntimeException invalid) {
            throw new ProviderFailureException("OpenF1 returned an invalid driver", invalid);
        }
    }

    /** Returns a nonnull, nonblank required provider field or rejects it. */
    private static <T> T required(T value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            throw new IllegalArgumentException("Missing required OpenF1 field " + field);
        }
        return value;
    }

    /**
     * Session fields decoded from an OpenF1 response.
     * @param sessionKey provider session identifier
     * @param sessionType provider session category
     * @param sessionName provider session name
     * @param year season year
     * @param countryName country name
     * @param dateStart offset timestamp of the session start
     * @param dateEnd offset timestamp of the session end
     * @param cancelled provider cancellation flag, if supplied
     */
    private record OpenF1Session(
            @JsonProperty("session_key") Integer sessionKey,
            @JsonProperty("session_type") String sessionType,
            @JsonProperty("session_name") String sessionName,
            @JsonProperty("year") Integer year,
            @JsonProperty("country_name") String countryName,
            @JsonProperty("date_start") String dateStart,
            @JsonProperty("date_end") String dateEnd,
            @JsonAlias({"cancelled", "is_cancelled", "session_key_cancelled"}) Boolean cancelled) {
    }

    /**
     * Driver fields decoded from an OpenF1 response.
     * @param driverNumber driver's racing number
     * @param fullName driver's display name
     * @param sessionKey provider session identifier
     */
    private record OpenF1Driver(
            @JsonProperty("driver_number") Integer driverNumber,
            @JsonProperty("full_name") String fullName,
            @JsonProperty("session_key") Integer sessionKey) {
    }
}
