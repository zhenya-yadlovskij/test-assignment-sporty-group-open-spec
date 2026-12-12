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
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CatalogQueryValidationFilter extends OncePerRequestFilter {
    private static final Set<String> ALLOWED_PARAMETERS = Set.of(
            "filters[sessionType][$eqi]",
            "filters[year][$eq]",
            "filters[country][$eqi]",
            "pagination[page]",
            "pagination[pageSize]");

    private final ObjectMapper objectMapper;

    public CatalogQueryValidationFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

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
            if (!ALLOWED_PARAMETERS.contains(name)) {
                writeError(response, name);
                return;
            }
            if (request.getParameterValues(name).length != 1) {
                writeError(response, name);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isCatalogRequest(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                && (request.getContextPath() + "/api/events").equals(request.getRequestURI());
    }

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
