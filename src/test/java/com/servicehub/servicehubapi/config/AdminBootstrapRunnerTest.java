package com.servicehub.servicehubapi.config;

import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários - AdminBootstrapRunner")
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Deve criar ADMIN inicial quando configurado e ainda não existir ADMIN")
    void createsInitialAdminWhenConfigured() {
        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepository, passwordEncoder, "Admin@ServiceHub.com", "Admin1234", "Admin Chefe");

        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("admin@servicehub.com")).thenReturn(false);
        when(passwordEncoder.encode("Admin1234")).thenReturn("$2a$10$encoded");

        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, times(1)).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("admin@servicehub.com");
        assertThat(saved.getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getActive()).isTrue();
    }

    @Test
    @DisplayName("Não deve criar ADMIN se variáveis estiverem vazias ou já houver ADMIN")
    void skipsWhenMissingEnvOrAdminAlreadyExists() {
        AdminBootstrapRunner emptyRunner = new AdminBootstrapRunner(
                userRepository, passwordEncoder, "", "", "Admin");
        emptyRunner.run(new DefaultApplicationArguments());
        verify(userRepository, never()).save(any());

        AdminBootstrapRunner existingRunner = new AdminBootstrapRunner(
                userRepository, passwordEncoder, "admin@servicehub.com", "Admin1234", "Admin");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);
        existingRunner.run(new DefaultApplicationArguments());
        verify(userRepository, never()).save(any());
    }
}
