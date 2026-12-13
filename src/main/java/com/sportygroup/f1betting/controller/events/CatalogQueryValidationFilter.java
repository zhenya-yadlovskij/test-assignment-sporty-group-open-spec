package com.sportygroup.f1betting.controller.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.f1betting.dto.generated.ErrorResponse;
import com.sportygroup.f1betting.dto.generated.ErrorResponseError;
import com.sportygroup.f1betting.utils.validator.CatalogQueryParameters;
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

/** Rejects unsupported or repeated query parameters on catalog requests. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class CatalogQueryValidationFilter extends OncePerRequestFilter {
    /** Serializes validation errors in the generated API envelope. */
    private final ObjectMapper objectMapper;

    /** Checks catalog parameter names and multiplicity before dispatching the request. */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!isCatalogRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        var names = request.getParameterNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (!CatalogQueryParameters.isAllowed(name, request.getParameterValues(name).length)) {
                writeError(response, name);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    /** Identifies GET requests for the catalog endpoint under the current context path. */
    private static boolean isCatalogRequest(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                && (request.getContextPath() + "/api/events").equals(request.getRequestURI());
    }

    /** Writes a JSON HTTP 400 response naming the offending query parameter. */
    private void writeError(HttpServletResponse response, String parameter) throws IOException {
        var error = new ErrorResponseError(400, "ValidationError",
                "Unsupported or repeated query parameter: " + parameter,
                Map.of("parameter", parameter));
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(null, error));
    }
}
