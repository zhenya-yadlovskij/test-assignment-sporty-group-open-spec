package com.sportygroup.f1betting.adapter.provider.openf1;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sportygroup.f1betting.application.provider.F1EventProvider;
import com.sportygroup.f1betting.application.provider.ProviderFailureException;
import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderRequestBudgetExceededException;
import com.sportygroup.f1betting.application.provider.ProviderSession;
import com.sportygroup.f1betting.application.provider.ProviderSettings;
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

@Component
@EnableConfigurationProperties(ProviderSettings.class)
public class OpenF1EventProvider implements F1EventProvider {
    private final RestClient client;
    private final ProviderSettings settings;
    private long windowStartedAt;
    private int requestsInWindow;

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

    @Override
    public List<ProviderSession> findSessions() {
        return get("/sessions", new ParameterizedTypeReference<List<OpenF1Session>>() {})
                .stream().map(OpenF1EventProvider::normalize).toList();
    }

    @Override
    public List<ProviderParticipant> findParticipants(String providerSessionKey) {
        if (providerSessionKey == null || !providerSessionKey.matches("[0-9]+")) {
            throw new IllegalArgumentException("Provider session key must be numeric");
        }
        return get("/drivers?session_key={sessionKey}",
                new ParameterizedTypeReference<List<OpenF1Driver>>() {}, providerSessionKey)
                .stream().map(OpenF1EventProvider::normalize).toList();
    }

    private <T> T get(String path, ParameterizedTypeReference<T> responseType, Object... uriVariables) {
        consumeRequestBudget();
        try {
            return client.get().uri(path, uriVariables).retrieve().body(responseType);
        } catch (RestClientException failure) {
            throw new ProviderFailureException("OpenF1 request failed", failure);
        }
    }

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

    private static ProviderParticipant normalize(OpenF1Driver driver) {
        try {
            return new ProviderParticipant(
                    required(driver.driverNumber(), "driver_number"),
                    required(driver.fullName(), "full_name"));
        } catch (RuntimeException invalid) {
            throw new ProviderFailureException("OpenF1 returned an invalid driver", invalid);
        }
    }

    private static <T> T required(T value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            throw new IllegalArgumentException("Missing required OpenF1 field " + field);
        }
        return value;
    }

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

    private record OpenF1Driver(
            @JsonProperty("driver_number") Integer driverNumber,
            @JsonProperty("full_name") String fullName,
            @JsonProperty("session_key") Integer sessionKey) {
    }
}
