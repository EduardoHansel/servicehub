package com.servicehub.servicehubapi.exception;

import com.servicehub.servicehubapi.security.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Tratamento global de exceções: converte falhas em respostas RFC 9457 ({@link ProblemDetail})
 * com {@code Content-Type: application/problem+json} e nunca expõe stack traces ao cliente.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> resourceNotFound(ResourceNotFoundException e, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, ProblemDetailFactory.NOT_FOUND,
                "Recurso não encontrado", e.getMessage(), request);
    }

    @ExceptionHandler(EmailAreadyExistsException.class)
    public ResponseEntity<ProblemDetail> emailAlreadyExists(EmailAreadyExistsException e, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ProblemDetailFactory.EMAIL_ALREADY_EXISTS,
                "E-mail já cadastrado", e.getMessage(), request);
    }

    @ExceptionHandler(InvalidStatusTransitionException.class)
    public ResponseEntity<ProblemDetail> invalidTransition(InvalidStatusTransitionException e,
                                                           HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ProblemDetailFactory.INVALID_TRANSITION,
                "Transição de status inválida", e.getMessage(), request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ProblemDetail> businessRule(BusinessRuleException e, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ProblemDetailFactory.BUSINESS_RULE,
                "Regra de negócio violada", e.getMessage(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> dataIntegrity(DataIntegrityViolationException e, HttpServletRequest request) {
        log.warn("Violação de integridade em {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return build(HttpStatus.CONFLICT, ProblemDetailFactory.BUSINESS_RULE,
                "Conflito de integridade", "A operação viola uma restrição de integridade dos dados.", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException e, HttpServletRequest request) {
        List<FieldMessage> errors = new ArrayList<>();
        for (FieldError f : e.getBindingResult().getFieldErrors()) {
            errors.add(new FieldMessage(f.getField(), f.getDefaultMessage()));
        }
        e.getBindingResult().getGlobalErrors()
                .forEach(g -> errors.add(new FieldMessage(g.getObjectName(), g.getDefaultMessage())));

        ProblemDetail problem = ProblemDetailFactory.create(
                HttpStatus.BAD_REQUEST.value(),
                ProblemDetailFactory.VALIDATION_ERROR,
                "Dados inválidos",
                "Um ou mais campos estão inválidos.",
                request,
                errors
        );
        return ProblemDetailFactory.toResponse(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> constraintViolation(ConstraintViolationException e,
                                                             HttpServletRequest request) {
        List<FieldMessage> errors = e.getConstraintViolations().stream()
                .map(v -> new FieldMessage(v.getPropertyPath().toString(), v.getMessage()))
                .toList();

        ProblemDetail problem = ProblemDetailFactory.create(
                HttpStatus.BAD_REQUEST.value(),
                ProblemDetailFactory.VALIDATION_ERROR,
                "Dados inválidos",
                "Um ou mais parâmetros estão inválidos.",
                request,
                errors
        );
        return ProblemDetailFactory.toResponse(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> notReadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        String detail = "O corpo da requisição é inválido ou contém JSON malformado.";

        Throwable cause = e.getCause();
        if (cause instanceof InvalidFormatException ife && ife.getTargetType() != null && ife.getTargetType().isEnum()) {
            String accepted = Arrays.stream(ife.getTargetType().getEnumConstants())
                    .map(Object::toString)
                    .collect(Collectors.joining(", "));
            String field = ife.getPath().isEmpty() ? "campo" : ife.getPath().getLast().getPropertyName();
            detail = String.format("Valor inválido '%s' para '%s'. Valores aceitos: %s.",
                    ife.getValue(), field, accepted);
        }

        return build(HttpStatus.BAD_REQUEST, ProblemDetailFactory.VALIDATION_ERROR,
                "Dados inválidos", detail, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> typeMismatch(MethodArgumentTypeMismatchException e,
                                                      HttpServletRequest request) {
        String detail = "Parâmetro '" + e.getName() + "' possui valor inválido.";
        Class<?> requiredType = e.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            String accepted = Arrays.stream(requiredType.getEnumConstants())
                    .map(Object::toString)
                    .collect(Collectors.joining(", "));
            detail = String.format("Valor inválido '%s' para o parâmetro '%s'. Valores aceitos: %s.",
                    e.getValue(), e.getName(), accepted);
        }
        return build(HttpStatus.BAD_REQUEST, ProblemDetailFactory.VALIDATION_ERROR,
                "Dados inválidos", detail, request);
    }

    @ExceptionHandler({PropertyReferenceException.class, MissingServletRequestParameterException.class,
            IllegalArgumentException.class})
    public ResponseEntity<ProblemDetail> badParameter(Exception e, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, ProblemDetailFactory.VALIDATION_ERROR,
                "Dados inválidos", "Um ou mais parâmetros da requisição são inválidos.", request);
    }

    @ExceptionHandler({BadCredentialsException.class, DisabledException.class})
    public ResponseEntity<ProblemDetail> badCredentials(AuthenticationException e, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, ProblemDetailFactory.UNAUTHORIZED,
                "Não autenticado", "Credenciais inválidas ou conta inativa.", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> authentication(AuthenticationException e, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, ProblemDetailFactory.UNAUTHORIZED,
                "Não autenticado", "Autenticação necessária.", request);
    }

    /**
     * Negações vindas de {@code @PreAuthorize} ou de checagens de titularidade (BOLA):
     * 401 para requisições anônimas e 403 para usuários autenticados sem permissão.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> accessDenied(AccessDeniedException e, HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()) {
            return build(HttpStatus.UNAUTHORIZED, ProblemDetailFactory.UNAUTHORIZED,
                    "Não autenticado", "Autenticação necessária.", request);
        }
        return build(HttpStatus.FORBIDDEN, ProblemDetailFactory.FORBIDDEN,
                "Acesso negado", "Você não tem permissão para executar esta operação.", request);
    }

    /**
     * Demais exceções. Exceções padrão do Spring MVC (404 de rota, 405, 415...) mantêm seu status em ProblemDetail;
     * qualquer outra falha vira 500 genérico pedindo o X-Request-Id, sem detalhes internos na resposta.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> generic(Exception e, HttpServletRequest request) {
        if (e instanceof ErrorResponse errorResponse) {
            HttpStatusCode code = errorResponse.getStatusCode();
            HttpStatus resolved = HttpStatus.resolve(code.value());
            String title = resolved != null ? resolved.getReasonPhrase() : "Erro";
            String type = switch (code.value()) {
                case 404 -> ProblemDetailFactory.NOT_FOUND;
                case 400 -> ProblemDetailFactory.VALIDATION_ERROR;
                case 401 -> ProblemDetailFactory.UNAUTHORIZED;
                case 403 -> ProblemDetailFactory.FORBIDDEN;
                case 409 -> ProblemDetailFactory.BUSINESS_RULE;
                default -> ProblemDetailFactory.TYPE_PREFIX + "http-" + code.value();
            };
            return build(code.value(), type, title, title, request);
        }
        String requestId = RequestIdFilter.getOrGenerate(request);
        log.error("Erro inesperado [X-Request-Id={}] em {} {}", requestId, request.getMethod(),
                request.getRequestURI(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ProblemDetailFactory.INTERNAL_ERROR,
                "Erro interno",
                "Ocorreu um erro inesperado. Informe o X-Request-Id '" + requestId + "' ao suporte.",
                request);
    }

    private ResponseEntity<ProblemDetail> build(HttpStatus status, String type, String title, String detail,
                                                HttpServletRequest request) {
        return build(status.value(), type, title, detail, request);
    }

    private ResponseEntity<ProblemDetail> build(int status, String type, String title, String detail,
                                                HttpServletRequest request) {
        ProblemDetail problem = ProblemDetailFactory.create(status, type, title, detail, request, null);
        return ProblemDetailFactory.toResponse(problem);
    }
}
