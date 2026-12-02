package com.servicehub.servicehubapi.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Testes Unitários - GlobalExceptionHandler")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/test");

    @Test
    void handleResourceNotFound() {
        ResponseEntity<ProblemDetail> response = handler.resourceNotFound(
                new ResourceNotFoundException("Não encontrado"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.NOT_FOUND));
        assertThat(response.getBody().getTitle()).isEqualTo("Recurso não encontrado");
        assertThat(response.getBody().getProperties()).containsKey("timestamp");
    }

    @Test
    void handleEmailAlreadyExists() {
        ResponseEntity<ProblemDetail> response = handler.emailAlreadyExists(
                new EmailAreadyExistsException("Email já existe"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.EMAIL_ALREADY_EXISTS));
    }

    @Test
    void handleBusinessRule() {
        ResponseEntity<ProblemDetail> response = handler.businessRule(
                new BusinessRuleException("Regra violada"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.BUSINESS_RULE));
    }

    @Test
    void handleInvalidTransition() {
        ResponseEntity<ProblemDetail> response = handler.invalidTransition(
                new InvalidStatusTransitionException("Não é possível mudar de COMPLETED para PENDING."), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.INVALID_TRANSITION));
        assertThat(response.getBody().getTitle()).isEqualTo("Transição de status inválida");
    }

    @Test
    void handleBadCredentials() {
        ResponseEntity<ProblemDetail> response = handler.badCredentials(
                new BadCredentialsException("Senha errada"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.UNAUTHORIZED));
        assertThat(response.getBody().getDetail()).isEqualTo("Credenciais inválidas ou conta inativa.");
    }

    @Test
    void handleAccessDenied() {
        ResponseEntity<ProblemDetail> response = handler.accessDenied(
                new AccessDeniedException("Sem permissão"), request);

        assertThat(response.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    @Test
    void handleGenericException() {
        ResponseEntity<ProblemDetail> response = handler.generic(
                new RuntimeException("Falha inesperada"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getType()).isEqualTo(URI.create(ProblemDetailFactory.INTERNAL_ERROR));
        assertThat(response.getBody().getDetail()).contains("X-Request-Id");
    }
}
