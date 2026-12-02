package com.servicehub.servicehubapi.integration;

import com.servicehub.servicehubapi.dto.auth.LoginRequestDTO;
import com.servicehub.servicehubapi.dto.auth.LoginResponseDTO;
import com.servicehub.servicehubapi.dto.user.CreateUserDTO;
import com.servicehub.servicehubapi.dto.user.ResponseUserDTO;
import com.servicehub.servicehubapi.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes de integração ponta a ponta (E2E): autenticação, rotas protegidas (401 sem token),
 * rotas públicas, paginação, CORS e header X-Request-Id.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@DisplayName("Testes de Integração - Auth, Segurança e Contrato HTTP")
class AuthAndUserIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @DisplayName("Fluxo completo: Register -> Login -> /auth/me -> /users/{id}")
    void fullAuthFlow() {
        CreateUserDTO createDTO = new CreateUserDTO();
        createDTO.setFullName("Cliente Integracao");
        createDTO.setEmail("integracao@servicehub.com");
        createDTO.setPassword("SenhaSegura123");
        createDTO.setPhone("11999991111");
        createDTO.setRole(Role.CLIENT);

        ResponseEntity<ResponseUserDTO> createResp = restTemplate.postForEntity(
                "/api/v1/auth/register", createDTO, ResponseUserDTO.class);

        assertThat(createResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createResp.getHeaders().getFirst("Location")).startsWith("/api/v1/users/");
        assertThat(createResp.getHeaders().getFirst("X-Request-Id")).isNotBlank();
        assertThat(createResp.getBody()).isNotNull();
        Long createdUserId = createResp.getBody().getId();
        assertThat(createdUserId).isPositive();

        LoginRequestDTO loginDTO = new LoginRequestDTO("integracao@servicehub.com", "SenhaSegura123");
        ResponseEntity<LoginResponseDTO> loginResp = restTemplate.postForEntity(
                "/api/v1/auth/login", loginDTO, LoginResponseDTO.class);

        assertThat(loginResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loginResp.getBody()).isNotNull();
        String token = loginResp.getBody().accessToken();
        assertThat(token).isNotBlank();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<ResponseUserDTO> meResp = restTemplate.exchange(
                "/api/v1/auth/me", HttpMethod.GET, entity, ResponseUserDTO.class);
        assertThat(meResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(meResp.getBody()).isNotNull();
        assertThat(meResp.getBody().getEmail()).isEqualTo("integracao@servicehub.com");

        ResponseEntity<ResponseUserDTO> userResp = restTemplate.exchange(
                "/api/v1/users/" + createdUserId, HttpMethod.GET, entity, ResponseUserDTO.class);
        assertThat(userResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(userResp.getBody()).isNotNull();
        assertThat(userResp.getBody().getEmail()).isEqualTo("integracao@servicehub.com");
    }

    @Test
    @DisplayName("Segurança - Todas as rotas protegidas devem retornar 401 sem token JWT")
    void protectedRoutes_WithoutToken_Return401() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());

        record Route(HttpMethod method, String path) {}
        List<Route> protectedRoutes = List.of(
                new Route(HttpMethod.GET, "/api/v1/auth/me"),
                new Route(HttpMethod.GET, "/api/v1/users"),
                new Route(HttpMethod.GET, "/api/v1/users/1"),
                new Route(HttpMethod.PUT, "/api/v1/users/1"),
                new Route(HttpMethod.DELETE, "/api/v1/users/1"),
                new Route(HttpMethod.PATCH, "/api/v1/users/1/role"),
                new Route(HttpMethod.PATCH, "/api/v1/users/1/active"),
                new Route(HttpMethod.POST, "/api/v1/services"),
                new Route(HttpMethod.PUT, "/api/v1/services/1"),
                new Route(HttpMethod.DELETE, "/api/v1/services/1"),
                new Route(HttpMethod.POST, "/api/v1/service-requests"),
                new Route(HttpMethod.GET, "/api/v1/service-requests"),
                new Route(HttpMethod.GET, "/api/v1/service-requests/1"),
                new Route(HttpMethod.PATCH, "/api/v1/service-requests/1/status"),
                new Route(HttpMethod.POST, "/api/v1/service-requests/1/reviews"),
                new Route(HttpMethod.GET, "/actuator/metrics"),
                new Route(HttpMethod.GET, "/actuator/prometheus")
        );

        for (Route route : protectedRoutes) {
            ResponseEntity<String> resp = restTemplate.exchange(
                    route.path(), route.method(), new HttpEntity<>(new HttpHeaders()), String.class);
            assertThat(resp.getStatusCode())
                    .as("Esperado 401 para %s %s sem token", route.method(), route.path())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(resp.getHeaders().getContentType()).isNotNull();
            assertThat(resp.getHeaders().getContentType().toString()).contains("application/problem+json");
        }
    }

    @Test
    @DisplayName("Contrato - Rotas públicas, X-Request-Id, CORS http://localhost:5173 e paginação máxima 100")
    void publicRoutesTrackingCorsAndPagination() {
        // Info público com X-Request-Id preservado e status "OK"
        HttpHeaders reqHeaders = new HttpHeaders();
        reqHeaders.set("X-Request-Id", "teste-rastreio-001");
        ResponseEntity<String> infoResp = restTemplate.exchange(
                "/api/v1/info", HttpMethod.GET, new HttpEntity<>(reqHeaders), String.class);
        assertThat(infoResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(infoResp.getHeaders().getFirst("X-Request-Id")).isEqualTo("teste-rastreio-001");
        assertThat(infoResp.getBody()).contains("\"status\":\"OK\"");

        // Actuator health e info públicos
        ResponseEntity<String> healthResp = restTemplate.getForEntity("/actuator/health", String.class);
        assertThat(healthResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/actuator/info", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        // OpenAPI /api-docs e grupo /api-docs/v1 públicos
        assertThat(restTemplate.getForEntity("/api-docs", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/api-docs/v1", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        // Paginação: size=500 deve devolver size=100, nunca erro
        ResponseEntity<String> pageResp = restTemplate.getForEntity("/api/v1/services?page=0&size=500", String.class);
        assertThat(pageResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(pageResp.getBody()).contains("\"size\":100");

        // CORS preflight para http://localhost:5173
        HttpHeaders corsHeaders = new HttpHeaders();
        corsHeaders.setOrigin("http://localhost:5173");
        corsHeaders.setAccessControlRequestMethod(HttpMethod.PATCH);
        corsHeaders.setAccessControlRequestHeaders(List.of("Authorization", "Content-Type"));
        ResponseEntity<Void> corsResp = restTemplate.exchange(
                "/api/v1/service-requests/1/status", HttpMethod.OPTIONS, new HttpEntity<>(corsHeaders), Void.class);
        assertThat(corsResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(corsResp.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost:5173");
    }
}
