package com.sportygroup.f1betting.adapter.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.f1betting.http.generated.model.ErrorResponse;
import com.sportygroup.f1betting.http.generated.model.ErrorResponseError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class OutcomeCredentialFilter extends OncePerRequestFilter {
    private final OutcomeCredentialVerifier verifier;
    private final ObjectMapper objectMapper;

    public OutcomeCredentialFilter(OutcomeCredentialVerifier verifier, ObjectMapper objectMapper) {
        this.verifier = verifier;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = request.getServletPath().isEmpty() ? request.getRequestURI() : request.getServletPath();
        return !"PUT".equals(request.getMethod())
                || !path.matches("/api/events/[^/]+/outcome");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            verifier.verify(request.getHeader("X-Outcome-Credential"));
            chain.doFilter(request, response);
        } catch (com.sportygroup.f1betting.application.outcome.OutcomeUnauthorizedException exception) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            var error = new ErrorResponseError(401, "UnauthorizedError", exception.getMessage(), Map.of());
            objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(null, error));
        }
    }
}
