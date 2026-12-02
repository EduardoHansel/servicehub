package com.servicehub.servicehubapi.exception;

import com.servicehub.servicehubapi.security.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fábrica centralizada para respostas de erro RFC 9457 ({@link ProblemDetail})
 * garantindo consistência entre {@link GlobalExceptionHandler} e os filtros de segurança.
 */
public final class ProblemDetailFactory {

    public static final String TYPE_PREFIX = "urn:servicehub:problem:";
    public static final String VALIDATION_ERROR = TYPE_PREFIX + "validation-error";
    public static final String UNAUTHORIZED = TYPE_PREFIX + "unauthorized";
    public static final String FORBIDDEN = TYPE_PREFIX + "forbidden";
    public static final String NOT_FOUND = TYPE_PREFIX + "not-found";
    public static final String EMAIL_ALREADY_EXISTS = TYPE_PREFIX + "email-already-exists";
    public static final String BUSINESS_RULE = TYPE_PREFIX + "business-rule";
    public static final String INVALID_TRANSITION = TYPE_PREFIX + "invalid-transition";
    public static final String TOO_MANY_REQUESTS = TYPE_PREFIX + "too-many-requests";
    public static final String INTERNAL_ERROR = TYPE_PREFIX + "internal-error";

    private ProblemDetailFactory() {
    }

    public static ProblemDetail create(HttpStatus status, String type, String title, String detail,
                                       HttpServletRequest request) {
        return create(status.value(), type, title, detail, request, null);
    }

    public static ProblemDetail create(int status, String type, String title, String detail,
                                       HttpServletRequest request, List<FieldMessage> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(status), detail);
        problem.setType(URI.create(type));
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        if (errors != null && !errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }

    public static ResponseEntity<ProblemDetail> toResponse(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    /**
     * Converte um {@link ProblemDetail} para mapa plano (propriedades no nível raiz),
     * garantindo serialização idêntica à RFC 9457 fora do {@code HttpMessageConverter} do Spring MVC.
     */
    public static Map<String, Object> toFlatMap(HttpStatus status, String type, String title, String detail,
                                                HttpServletRequest request) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type);
        map.put("title", title);
        map.put("status", status.value());
        map.put("detail", detail);
        map.put("instance", request.getRequestURI());
        map.put("timestamp", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        map.put("requestId", RequestIdFilter.getOrGenerate(request));
        return map;
    }
}
