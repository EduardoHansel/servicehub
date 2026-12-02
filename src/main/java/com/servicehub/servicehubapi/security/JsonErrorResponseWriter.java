package com.servicehub.servicehubapi.security;

import com.servicehub.servicehubapi.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Escreve respostas de erro no formato RFC 9457 ({@code application/problem+json})
 * para falhas que acontecem nos filtros (antes de chegar aos controllers):
 * 401, 403 e 429.
 */
@Component
public class JsonErrorResponseWriter {

    private final JsonMapper jsonMapper;

    public JsonErrorResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void write(HttpServletRequest request, HttpServletResponse response,
                      HttpStatus status, String title, String detail) throws IOException {
        String type = switch (status) {
            case UNAUTHORIZED -> ProblemDetailFactory.UNAUTHORIZED;
            case FORBIDDEN -> ProblemDetailFactory.FORBIDDEN;
            case TOO_MANY_REQUESTS -> ProblemDetailFactory.TOO_MANY_REQUESTS;
            default -> ProblemDetailFactory.TYPE_PREFIX + "http-" + status.value();
        };

        Map<String, Object> body = ProblemDetailFactory.toFlatMap(status, type, title, detail, request);
        response.setHeader(RequestIdFilter.HEADER_NAME, String.valueOf(body.get("requestId")));
        body.remove("requestId");

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(body));
    }
}
