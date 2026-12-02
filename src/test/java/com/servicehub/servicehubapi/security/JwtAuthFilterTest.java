package com.servicehub.servicehubapi.security;

import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("Testes Unitários - JwtAuthFilter")
class JwtAuthFilterTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final JwtAuthFilter filter = new JwtAuthFilter(jwtService, userRepository);

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Deve autenticar requisição com cabeçalho Bearer válido e usuário ativo")
    void authenticateValidBearer() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid.token.here");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        UserPrincipal principal = UserPrincipal.fromToken(1L, "user@test.com", Role.CLIENT);
        User activeUser = new User();
        activeUser.setId(1L);
        activeUser.setEmail("user@test.com");
        activeUser.setRole(Role.CLIENT);
        activeUser.setActive(true);

        when(jwtService.parseToken("valid.token.here")).thenReturn(Optional.of(principal));
        when(userRepository.findById(1L)).thenReturn(Optional.of(activeUser));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        UserPrincipal authPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(authPrincipal.id()).isEqualTo(1L);
        assertThat(authPrincipal.role()).isEqualTo(Role.CLIENT);
    }

    @Test
    @DisplayName("RN11 - Não deve autenticar quando usuário estiver inativo no banco")
    void rejectInactiveUserToken() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid.token.inactive");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        UserPrincipal principal = UserPrincipal.fromToken(2L, "inactive@test.com", Role.CLIENT);
        User inactiveUser = new User();
        inactiveUser.setId(2L);
        inactiveUser.setEmail("inactive@test.com");
        inactiveUser.setRole(Role.CLIENT);
        inactiveUser.setActive(false);

        when(jwtService.parseToken("valid.token.inactive")).thenReturn(Optional.of(principal));
        when(userRepository.findById(2L)).thenReturn(Optional.of(inactiveUser));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Não deve autenticar quando cabeçalho não contiver Bearer")
    void ignoreWithoutBearer() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(jwtService, never()).parseToken(any());
    }
}
