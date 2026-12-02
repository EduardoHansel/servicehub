package com.servicehub.servicehubapi.integration;

import com.servicehub.servicehubapi.dto.auth.LoginRequestDTO;
import com.servicehub.servicehubapi.dto.auth.LoginResponseDTO;
import com.servicehub.servicehubapi.dto.request.CreateServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.ResponseServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.UpdateServiceRequestStatusDTO;
import com.servicehub.servicehubapi.dto.review.CreateReviewDTO;
import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.dto.service.CreateServiceDTO;
import com.servicehub.servicehubapi.dto.service.ResponseServiceDTO;
import com.servicehub.servicehubapi.dto.service.UpdateServiceDTO;
import com.servicehub.servicehubapi.dto.user.CreateUserDTO;
import com.servicehub.servicehubapi.dto.user.ResponseUserDTO;
import com.servicehub.servicehubapi.dto.user.UpdateUserActiveDTO;
import com.servicehub.servicehubapi.dto.user.UpdateUserRoleDTO;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes de integração cobrindo todas as Regras de Negócio (RN01 a RN13) do Mapa de Construção.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@DisplayName("Testes de Integração - Regras de Negócio RN01 a RN13")
class BusinessRulesIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
    }

    @Test
    @DisplayName("RN01 - E-mail é único na plataforma, comparado sem diferenciar maiúsculas (409)")
    void rn01_duplicateEmailCaseInsensitiveReturns409() {
        String email = uniqueEmail("rn01");
        registerUser("Maria RN01", email, "Senha123", Role.CLIENT);

        CreateUserDTO dup = new CreateUserDTO();
        dup.setFullName("Maria Duplicada");
        dup.setEmail("  " + email.toUpperCase() + " ");
        dup.setPassword("Senha123");
        dup.setRole(Role.CLIENT);

        ResponseEntity<String> resp = restTemplate.postForEntity("/api/v1/auth/register", dup, String.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody()).contains("urn:servicehub:problem:email-already-exists");
    }

    @Test
    @DisplayName("RN02 - Senha é gravada só como hash BCrypt e nunca sai em resposta nenhuma")
    void rn02_passwordStoredAsBcryptAndNeverExposed() {
        String email = uniqueEmail("rn02");
        ResponseEntity<String> rawReg = restTemplate.postForEntity(
                "/api/v1/auth/register",
                buildUserDto("User RN02", email, "Senha123", Role.CLIENT),
                String.class);

        assertThat(rawReg.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(rawReg.getBody()).doesNotContain("password").doesNotContain("Senha123");

        User saved = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(saved.getPasswordHash()).contains("$2a$");
        assertThat(saved.getPasswordHash()).doesNotContain("Senha123");

        String token = login(email, "Senha123");
        ResponseEntity<String> rawMe = restTemplate.exchange(
                "/api/v1/auth/me", HttpMethod.GET, authEntity(null, token), String.class);
        assertThat(rawMe.getBody()).doesNotContain("password").doesNotContain("passwordHash");
    }

    @Test
    @DisplayName("RN03 - Cadastro só aceita CLIENT ou PROVIDER (ADMIN -> 400); só ADMIN altera papéis (403)")
    void rn03_onlyClientOrProviderOnRegisterAndOnlyAdminChangesRole() {
        CreateUserDTO adminAttempt = buildUserDto("Fake Admin", uniqueEmail("rn03a"), "Senha123", Role.ADMIN);
        ResponseEntity<String> regResp = restTemplate.postForEntity("/api/v1/auth/register", adminAttempt, String.class);
        assertThat(regResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        String userEmail = uniqueEmail("rn03b");
        ResponseUserDTO user = registerUser("User RN03", userEmail, "Senha123", Role.CLIENT);
        String userToken = login(userEmail, "Senha123");

        UpdateUserRoleDTO roleDto = new UpdateUserRoleDTO();
        roleDto.setRole(Role.PROVIDER);

        // Não-ADMIN tentando mudar papel -> 403
        ResponseEntity<String> forbiddenResp = restTemplate.exchange(
                "/api/v1/users/" + user.getId() + "/role",
                HttpMethod.PATCH, authEntity(roleDto, userToken), String.class);
        assertThat(forbiddenResp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // ADMIN alterando papel -> 200
        String adminToken = login("admin@servicehub.com", "Admin1234");
        ResponseEntity<ResponseUserDTO> okResp = restTemplate.exchange(
                "/api/v1/users/" + user.getId() + "/role",
                HttpMethod.PATCH, authEntity(roleDto, adminToken), ResponseUserDTO.class);
        assertThat(okResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(okResp.getBody().getRole()).isEqualTo(Role.PROVIDER);
    }

    @Test
    @DisplayName("RN04 - Prestador de um serviço é sempre o usuário autenticado que o criou")
    void rn04_serviceProviderAlwaysComesFromToken() {
        String pEmail = uniqueEmail("rn04");
        ResponseUserDTO provider = registerUser("Prestador RN04", pEmail, "Senha123", Role.PROVIDER);
        String pToken = login(pEmail, "Senha123");

        // Mesmo enviando providerId falso no JSON, é ignorado e usa o usuário do token
        Map<String, Object> payload = Map.of(
                "title", "Instalação elétrica RN04",
                "description", "Tomadas",
                "price", new BigDecimal("150.00"),
                "category", "ELETRICA",
                "providerId", 999999
        );

        ResponseEntity<ResponseServiceDTO> resp = restTemplate.exchange(
                "/api/v1/services", HttpMethod.POST, authEntity(payload, pToken), ResponseServiceDTO.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getBody().getProviderId()).isEqualTo(provider.getId());
    }

    @Test
    @DisplayName("RN05 - Só o dono ou ADMIN altera ou desativa um serviço (403)")
    void rn05_onlyOwnerOrAdminModifiesOrDeletesService() {
        String p1Email = uniqueEmail("rn05p1");
        String p2Email = uniqueEmail("rn05p2");
        registerUser("Prestador 1", p1Email, "Senha123", Role.PROVIDER);
        registerUser("Prestador 2", p2Email, "Senha123", Role.PROVIDER);
        String p1Token = login(p1Email, "Senha123");
        String p2Token = login(p2Email, "Senha123");

        ResponseServiceDTO service = createService(p1Token, "Serviço RN05", "100.00");

        UpdateServiceDTO update = new UpdateServiceDTO();
        update.setTitle("Invasão");
        update.setPrice(new BigDecimal("50.00"));
        update.setCategory(Service_.ServiceCategory.ELETRICA);
        update.setActive(true);

        ResponseEntity<String> putForbidden = restTemplate.exchange(
                "/api/v1/services/" + service.getId(), HttpMethod.PUT, authEntity(update, p2Token), String.class);
        assertThat(putForbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<String> delForbidden = restTemplate.exchange(
                "/api/v1/services/" + service.getId(), HttpMethod.DELETE, authEntity(null, p2Token), String.class);
        assertThat(delForbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("RN06/RN07 - Abertura de ordem: ADMIN recebe 403; próprio serviço ou inativo recebe 409; totalPrice congelado")
    void rn06_rn07_orderCreationAndFrozenPrice() {
        String pEmail = uniqueEmail("rn06p");
        String cEmail = uniqueEmail("rn06c");
        registerUser("Prestador RN06", pEmail, "Senha123", Role.PROVIDER);
        registerUser("Cliente RN06", cEmail, "Senha123", Role.CLIENT);
        String pToken = login(pEmail, "Senha123");
        String cToken = login(cEmail, "Senha123");
        String adminToken = login("admin@servicehub.com", "Admin1234");

        ResponseServiceDTO service = createService(pToken, "Serviço RN06", "200.00");
        ResponseServiceDTO inactiveService = createService(pToken, "Serviço Inativo RN06", "100.00");
        restTemplate.exchange("/api/v1/services/" + inactiveService.getId(), HttpMethod.DELETE, authEntity(null, pToken), Void.class);

        // ADMIN não abre ordem -> 403
        CreateServiceRequestDTO orderReq = new CreateServiceRequestDTO();
        orderReq.setServiceId(service.getId());
        orderReq.setScheduledAt(LocalDateTime.now().plusDays(3));
        orderReq.setNotes("Teste");
        assertThat(restTemplate.exchange("/api/v1/service-requests", HttpMethod.POST,
                authEntity(orderReq, adminToken), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Próprio prestador não contrata próprio serviço -> 409
        assertThat(restTemplate.exchange("/api/v1/service-requests", HttpMethod.POST,
                authEntity(orderReq, pToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Serviço inativo -> 409
        CreateServiceRequestDTO inactiveReq = new CreateServiceRequestDTO();
        inactiveReq.setServiceId(inactiveService.getId());
        assertThat(restTemplate.exchange("/api/v1/service-requests", HttpMethod.POST,
                authEntity(inactiveReq, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Cliente contrata -> 201 com totalPrice congelado
        ResponseEntity<ResponseServiceRequestDTO> created = restTemplate.exchange(
                "/api/v1/service-requests", HttpMethod.POST, authEntity(orderReq, cToken), ResponseServiceRequestDTO.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().getTotalPrice()).isEqualByComparingTo("200.00");

        // RN07: Reajusta preço do serviço -> ordem existente permanece 200.00
        UpdateServiceDTO reprice = new UpdateServiceDTO();
        reprice.setTitle("Serviço RN06 Reajustado");
        reprice.setPrice(new BigDecimal("350.00"));
        reprice.setCategory(Service_.ServiceCategory.ELETRICA);
        reprice.setActive(true);
        restTemplate.exchange("/api/v1/services/" + service.getId(), HttpMethod.PUT, authEntity(reprice, pToken), ResponseServiceDTO.class);

        ResponseEntity<ResponseServiceRequestDTO> reloadedOrder = restTemplate.exchange(
                "/api/v1/service-requests/" + created.getBody().getId(), HttpMethod.GET,
                authEntity(null, cToken), ResponseServiceRequestDTO.class);
        assertThat(reloadedOrder.getBody().getTotalPrice()).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("RN08/RN09/RN10 - Fluxo completo: ciclo de vida, avaliação única após COMPLETED e bloqueio de exclusão com ordem ativa")
    void rn08_rn09_rn10_fullLifecycleAndReviews() {
        String pEmail = uniqueEmail("rn08p");
        String cEmail = uniqueEmail("rn08c");
        String otherEmail = uniqueEmail("rn08o");
        ResponseUserDTO provider = registerUser("Prestador RN08", pEmail, "Senha123", Role.PROVIDER);
        registerUser("Cliente RN08", cEmail, "Senha123", Role.CLIENT);
        registerUser("Estranho RN08", otherEmail, "Senha123", Role.CLIENT);

        String pToken = login(pEmail, "Senha123");
        String cToken = login(cEmail, "Senha123");
        String otherToken = login(otherEmail, "Senha123");
        String adminToken = login("admin@servicehub.com", "Admin1234");

        ResponseServiceDTO service = createService(pToken, "Serviço Completo", "180.00");

        CreateServiceRequestDTO orderReq = new CreateServiceRequestDTO();
        orderReq.setServiceId(service.getId());
        orderReq.setScheduledAt(LocalDateTime.now().plusDays(2));
        ResponseServiceRequestDTO order = restTemplate.exchange(
                "/api/v1/service-requests", HttpMethod.POST, authEntity(orderReq, cToken), ResponseServiceRequestDTO.class).getBody();

        // RN10: Não pode excluir serviço nem prestador enquanto ordem está PENDING
        assertThat(restTemplate.exchange("/api/v1/services/" + service.getId(), HttpMethod.DELETE,
                authEntity(null, pToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(restTemplate.exchange("/api/v1/users/" + provider.getId(), HttpMethod.DELETE,
                authEntity(null, adminToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // RN09: Não pode avaliar antes de COMPLETED -> 409
        CreateReviewDTO reviewDto = new CreateReviewDTO();
        reviewDto.setRating(5);
        reviewDto.setComment("Excelente!");
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId() + "/reviews", HttpMethod.POST,
                authEntity(reviewDto, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // RN08: Estranho recebe 403 antes da avaliação de transição
        UpdateServiceRequestStatusDTO acceptDto = new UpdateServiceRequestStatusDTO();
        acceptDto.setStatus(ServiceRequest.RequestStatus.ACCEPTED);
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId() + "/status", HttpMethod.PATCH,
                authEntity(acceptDto, otherToken), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // RN08: Cliente não pode aceitar -> 403
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId() + "/status", HttpMethod.PATCH,
                authEntity(acceptDto, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // RN08: Prestador aceita -> inicia -> conclui
        assertThat(patchStatus(order.getId(), ServiceRequest.RequestStatus.ACCEPTED, pToken).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(patchStatus(order.getId(), ServiceRequest.RequestStatus.IN_PROGRESS, pToken).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(patchStatus(order.getId(), ServiceRequest.RequestStatus.COMPLETED, pToken).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        // RN08: Transição inválida COMPLETED -> PENDING -> 409
        ResponseEntity<String> invalidTrans = patchStatus(order.getId(), ServiceRequest.RequestStatus.PENDING, pToken);
        assertThat(invalidTrans.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(invalidTrans.getBody()).contains("urn:servicehub:problem:invalid-transition");

        // RN09: Prestador não pode avaliar -> 403
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId() + "/reviews", HttpMethod.POST,
                authEntity(reviewDto, pToken), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // RN09: Cliente avalia após COMPLETED -> 201 + Location
        ResponseEntity<ResponseReviewDTO> revResp = restTemplate.exchange(
                "/api/v1/service-requests/" + order.getId() + "/reviews", HttpMethod.POST,
                authEntity(reviewDto, cToken), ResponseReviewDTO.class);
        assertThat(revResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(revResp.getHeaders().getFirst("Location")).startsWith("/api/v1/reviews/");

        // RN09: Segunda avaliação na mesma ordem -> 409
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId() + "/reviews", HttpMethod.POST,
                authEntity(reviewDto, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Filtros públicos de serviços (category, providerId, minPrice, maxPrice, q)
        ResponseEntity<String> filteredServices = restTemplate.getForEntity(
                "/api/v1/services?category=ELETRICA&providerId=" + provider.getId()
                        + "&minPrice=100.00&maxPrice=250.00&q=completo",
                String.class);
        assertThat(filteredServices.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(filteredServices.getBody()).contains("Serviço Completo");

        // Listagem paginada de ordens com filtros status e role=client|provider e validação de role inválido
        assertThat(restTemplate.exchange("/api/v1/service-requests?status=COMPLETED&role=client", HttpMethod.GET,
                authEntity(null, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/service-requests?status=COMPLETED&role=provider", HttpMethod.GET,
                authEntity(null, pToken), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/service-requests?role=client", HttpMethod.GET,
                authEntity(null, adminToken), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/service-requests?role=provider", HttpMethod.GET,
                authEntity(null, adminToken), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/service-requests", HttpMethod.GET,
                authEntity(null, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/service-requests?role=invalido", HttpMethod.GET,
                authEntity(null, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Rotas públicas de avaliação
        assertThat(restTemplate.getForEntity("/api/v1/reviews/" + revResp.getBody().getId(), ResponseReviewDTO.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/api/v1/services/" + service.getId() + "/reviews", String.class)
                .getBody()).contains("Excelente!");

        // Observabilidade (Aula 15): métrica de negócio no /actuator/prometheus visível só para ADMIN
        assertThat(restTemplate.exchange("/actuator/prometheus", HttpMethod.GET,
                authEntity(null, cToken), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> promResp = restTemplate.exchange(
                "/actuator/prometheus", HttpMethod.GET, authEntity(null, adminToken), String.class);
        assertThat(promResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(promResp.getBody())
                .contains("servicehub_service_requests_transitions_total")
                .contains("to=\"COMPLETED\"");
    }

    @Test
    @DisplayName("RN11/RN12 - Desativar usuário desativa serviços, bloqueia login/token (401) e oculta serviço ao público (404)")
    void rn11_rn12_deactivateUserCascadesAndInvalidatesToken() {
        String pEmail = uniqueEmail("rn11p");
        ResponseUserDTO provider = registerUser("Prestador RN11", pEmail, "Senha123", Role.PROVIDER);
        String pToken = login(pEmail, "Senha123");
        String adminToken = login("admin@servicehub.com", "Admin1234");

        ResponseServiceDTO service = createService(pToken, "Serviço RN11", "120.00");

        // Desativa serviço manualmente primeiro para testar RN12 com dono ainda ativo
        assertThat(restTemplate.exchange("/api/v1/services/" + service.getId(), HttpMethod.DELETE,
                authEntity(null, pToken), Void.class).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // RN12: Público recebe 404; listagem não contém; dono e ADMIN continuam vendo
        assertThat(restTemplate.getForEntity("/api/v1/services/" + service.getId(), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(restTemplate.getForEntity("/api/v1/services?q=RN11", String.class)
                .getBody()).doesNotContain("Serviço RN11");
        assertThat(restTemplate.exchange("/api/v1/services/" + service.getId(), HttpMethod.GET,
                authEntity(null, pToken), ResponseServiceDTO.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.exchange("/api/v1/services/" + service.getId(), HttpMethod.GET,
                authEntity(null, adminToken), ResponseServiceDTO.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        // Cria outro serviço ativo e desativa o usuário via PATCH /users/{id}/active
        ResponseServiceDTO service2 = createService(pToken, "Serviço RN11 Ativo", "130.00");
        UpdateUserActiveDTO deactivate = new UpdateUserActiveDTO();
        deactivate.setActive(false);
        assertThat(restTemplate.exchange("/api/v1/users/" + provider.getId() + "/active", HttpMethod.PATCH,
                authEntity(deactivate, adminToken), ResponseUserDTO.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        // RN11: Serviço 2 foi desativado em cascata (404 ao público)
        assertThat(restTemplate.getForEntity("/api/v1/services/" + service2.getId(), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // RN11: Token antigo deixa de valer (401) e login falha (401)
        assertThat(restTemplate.exchange("/api/v1/auth/me", HttpMethod.GET,
                authEntity(null, pToken), String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        LoginRequestDTO loginReq = new LoginRequestDTO(pEmail, "Senha123");
        assertThat(restTemplate.postForEntity("/api/v1/auth/login", loginReq, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("RN13 - Pessoa só vê o próprio perfil e as ordens em que participa; ADMIN vê tudo (403)")
    void rn13_isolationOfProfilesAndOrders() {
        String c1Email = uniqueEmail("rn13c1");
        String c2Email = uniqueEmail("rn13c2");
        String pEmail = uniqueEmail("rn13p");
        ResponseUserDTO c1 = registerUser("Cliente 1", c1Email, "Senha123", Role.CLIENT);
        ResponseUserDTO c2 = registerUser("Cliente 2", c2Email, "Senha123", Role.CLIENT);
        registerUser("Prestador RN13", pEmail, "Senha123", Role.PROVIDER);

        String c1Token = login(c1Email, "Senha123");
        String c2Token = login(c2Email, "Senha123");
        String pToken = login(pEmail, "Senha123");
        String adminToken = login("admin@servicehub.com", "Admin1234");

        // C1 tentando ver perfil de C2 -> 403
        assertThat(restTemplate.exchange("/api/v1/users/" + c2.getId(), HttpMethod.GET,
                authEntity(null, c1Token), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // ADMIN vê perfil de C2 -> 200
        assertThat(restTemplate.exchange("/api/v1/users/" + c2.getId(), HttpMethod.GET,
                authEntity(null, adminToken), ResponseUserDTO.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        // C1 cria ordem, C2 não pode ver -> 403, ADMIN vê -> 200
        ResponseServiceDTO service = createService(pToken, "Serviço RN13", "90.00");
        CreateServiceRequestDTO orderReq = new CreateServiceRequestDTO();
        orderReq.setServiceId(service.getId());
        ResponseServiceRequestDTO order = restTemplate.exchange(
                "/api/v1/service-requests", HttpMethod.POST, authEntity(orderReq, c1Token), ResponseServiceRequestDTO.class).getBody();

        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId(), HttpMethod.GET,
                authEntity(null, c2Token), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(restTemplate.exchange("/api/v1/service-requests/" + order.getId(), HttpMethod.GET,
                authEntity(null, adminToken), ResponseServiceRequestDTO.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseUserDTO registerUser(String name, String email, String password, Role role) {
        ResponseEntity<ResponseUserDTO> resp = restTemplate.postForEntity(
                "/api/v1/auth/register", buildUserDto(name, email, password, role), ResponseUserDTO.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    private static CreateUserDTO buildUserDto(String name, String email, String password, Role role) {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setFullName(name);
        dto.setEmail(email);
        dto.setPassword(password);
        dto.setRole(role);
        return dto;
    }

    private String login(String email, String password) {
        ResponseEntity<LoginResponseDTO> resp = restTemplate.postForEntity(
                "/api/v1/auth/login", new LoginRequestDTO(email, password), LoginResponseDTO.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody().accessToken();
    }

    private ResponseServiceDTO createService(String token, String title, String price) {
        CreateServiceDTO dto = new CreateServiceDTO();
        dto.setTitle(title);
        dto.setDescription("Descrição " + title);
        dto.setPrice(new BigDecimal(price));
        dto.setCategory(Service_.ServiceCategory.ELETRICA);
        ResponseEntity<ResponseServiceDTO> resp = restTemplate.exchange(
                "/api/v1/services", HttpMethod.POST, authEntity(dto, token), ResponseServiceDTO.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    private ResponseEntity<String> patchStatus(Long orderId, ServiceRequest.RequestStatus status, String token) {
        UpdateServiceRequestStatusDTO dto = new UpdateServiceRequestStatusDTO();
        dto.setStatus(status);
        return restTemplate.exchange(
                "/api/v1/service-requests/" + orderId + "/status",
                HttpMethod.PATCH, authEntity(dto, token), String.class);
    }

    private static <T> HttpEntity<T> authEntity(T body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@servicehub.com";
    }
}
