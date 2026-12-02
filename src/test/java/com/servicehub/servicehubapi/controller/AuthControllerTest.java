package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.auth.LoginRequestDTO;
import com.servicehub.servicehubapi.dto.user.CreateUserDTO;
import com.servicehub.servicehubapi.dto.user.ResponseUserDTO;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.security.JwtService;
import com.servicehub.servicehubapi.security.UserPrincipal;
import com.servicehub.servicehubapi.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Testes da Camada Web - AuthController")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserService userService;

    @Test
    @DisplayName("POST /api/v1/auth/register - Deve cadastrar usuário e retornar 201 com Location")
    void register_Success() throws Exception {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setFullName("Maria Silva");
        dto.setEmail("maria@example.com");
        dto.setPassword("Senha123");
        dto.setRole(Role.PROVIDER);

        User user = new User();
        user.setId(7L);
        user.setFullName("Maria Silva");
        user.setEmail("maria@example.com");
        user.setRole(Role.PROVIDER);
        user.setActive(true);

        when(userService.createUser(any(CreateUserDTO.class))).thenReturn(new ResponseUserDTO(user));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/users/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.role").value("PROVIDER"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/register - RN03 - Deve retornar 400 ao tentar cadastrar com role ADMIN")
    void register_AdminRole_Returns400() throws Exception {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setFullName("Admin Fake");
        dto.setEmail("fake@example.com");
        dto.setPassword("Senha123");
        dto.setRole(Role.ADMIN);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:servicehub:problem:validation-error"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("POST /api/v1/auth/login - Deve autenticar e retornar 200 com token JWT")
    void login_Success() throws Exception {
        LoginRequestDTO request = new LoginRequestDTO("joao@example.com", "Senha123");
        UserPrincipal principal = UserPrincipal.fromToken(1L, "joao@example.com", Role.CLIENT);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        when(jwtService.generateToken(principal)).thenReturn("mocked.jwt.token");
        when(jwtService.getExpirationSeconds()).thenReturn(86400L);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("mocked.jwt.token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(86400));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login - Deve retornar 401 ProblemDetail quando credenciais forem inválidas")
    void login_InvalidCredentials_Returns401() throws Exception {
        LoginRequestDTO request = new LoginRequestDTO("joao@example.com", "senhaIncorreta");

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:servicehub:problem:unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login - Deve retornar 400 ProblemDetail quando formato do email for inválido")
    void login_InvalidEmail_Returns400() throws Exception {
        LoginRequestDTO request = new LoginRequestDTO("email-invalido", "Senha123");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors").isArray());
    }
}
