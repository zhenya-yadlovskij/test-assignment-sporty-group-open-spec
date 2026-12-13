package com.sportygroup.f1betting.controller.outcome;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.f1betting.dto.generated.ErrorResponse;
import com.sportygroup.f1betting.dto.generated.ErrorResponseError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/** Requires a trusted credential before dispatching outcome update requests. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@RequiredArgsConstructor
public class OutcomeCredentialFilter extends OncePerRequestFilter {
    /** Verifies the credential supplied in the request header. */
    private final OutcomeCredentialVerifier verifier;
    /** Serializes unauthorized responses in the generated API envelope. */
    private final ObjectMapper objectMapper;

    /** Filters only PUT requests targeting an event outcome. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = request.getServletPath().isEmpty() ? request.getRequestURI() : request.getServletPath();
        return !"PUT".equals(request.getMethod())
                || !path.matches("/api/events/[^/]+/outcome");
    }

    /** Verifies the credential and writes HTTP 401 when it is invalid. */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            verifier.verify(request.getHeader("X-Outcome-Credential"));
            chain.doFilter(request, response);
        } catch (com.sportygroup.f1betting.exceptions.outcome.OutcomeUnauthorizedException exception) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            var error = new ErrorResponseError(401, "UnauthorizedError", exception.getMessage(), Map.of());
            objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(null, error));
        }
    }
}
