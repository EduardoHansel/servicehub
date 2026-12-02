package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.user.CreateUserDTO;
import com.servicehub.servicehubapi.dto.user.ResponseUserDTO;
import com.servicehub.servicehubapi.dto.user.UpdateUserDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.EmailAreadyExistsException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.ServiceRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.repository.UserRepository;
import com.servicehub.servicehubapi.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários - UserService")
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private User sampleUser;
    private User adminUser;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        sampleUser = new User();
        sampleUser.setId(1L);
        sampleUser.setFullName("João da Silva");
        sampleUser.setEmail("joao@example.com");
        sampleUser.setPasswordHash("$2a$10$hashedPassword");
        sampleUser.setPhone("11999998888");
        sampleUser.setBio("Bio de teste");
        sampleUser.setAvatarUrl("https://example.com/avatar.jpg");
        sampleUser.setRole(Role.PROVIDER);
        sampleUser.setActive(true);

        adminUser = new User();
        adminUser.setId(99L);
        adminUser.setFullName("Admin");
        adminUser.setEmail("admin@servicehub.com");
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);

        adminPrincipal = UserPrincipal.from(adminUser);
    }

    @Test
    @DisplayName("RN02/RN03 - Deve criar usuário com sucesso e criptografar senha com BCrypt")
    void createUser_Success() {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setFullName("Maria Souza");
        dto.setEmail("  Maria@Example.com ");
        dto.setPassword("Senha123");
        dto.setPhone("11988887777");
        dto.setBio("Bio");
        dto.setRole(Role.PROVIDER);

        when(userRepository.existsByEmailIgnoreCase("maria@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Senha123")).thenReturn("$2a$10$encodedPassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(2L);
            return u;
        });

        ResponseUserDTO response = userService.createUser(dto);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(2L);
        assertThat(response.getEmail()).isEqualTo("maria@example.com");
        assertThat(response.getRole()).isEqualTo(Role.PROVIDER);

        verify(userRepository, times(1)).existsByEmailIgnoreCase("maria@example.com");
        verify(passwordEncoder, times(1)).encode("Senha123");
        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    @DisplayName("RN01 - Deve lançar EmailAreadyExistsException ao cadastrar e-mail duplicado sem diferenciar maiúsculas")
    void createUser_EmailAlreadyExists_ThrowsException() {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setEmail("JOAO@example.com");
        dto.setPassword("Senha123");
        dto.setRole(Role.CLIENT);

        when(userRepository.existsByEmailIgnoreCase("joao@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(dto))
                .isInstanceOf(EmailAreadyExistsException.class)
                .hasMessageContaining("Email já cadastrado.");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("RN03 - Cadastro público nunca atribui papel ADMIN")
    void createUser_NeverAssignsAdminRole() {
        CreateUserDTO dto = new CreateUserDTO();
        dto.setFullName("Tentativa Admin");
        dto.setEmail("tenta@example.com");
        dto.setPassword("Senha123");
        dto.setRole(Role.ADMIN);

        when(userRepository.existsByEmailIgnoreCase("tenta@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Senha123")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        ResponseUserDTO response = userService.createUser(dto);

        assertThat(response.getRole()).isEqualTo(Role.CLIENT);
    }

    @Test
    @DisplayName("Deve listar usuários de forma paginada")
    void findAll_ReturnsPage() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<User> userPage = new PageImpl<>(List.of(sampleUser), pageable, 1);
        when(userRepository.findAll(pageable)).thenReturn(userPage);

        Page<ResponseUserDTO> result = userService.findAll(pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getEmail()).isEqualTo("joao@example.com");
    }

    @Test
    @DisplayName("Deve buscar usuário por ID com sucesso")
    void findById_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        ResponseUserDTO response = userService.findById(1L);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getFullName()).isEqualTo("João da Silva");
    }

    @Test
    @DisplayName("Deve lançar ResourceNotFoundException quando ID não existir")
    void findById_NotFound_ThrowsException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Deve atualizar apenas nome, telefone, bio e avatar sem alterar e-mail")
    void updateUser_Success() {
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setFullName("João Atualizado");
        dto.setPhone("11977776666");
        dto.setBio("Nova bio");
        dto.setAvatarUrl("https://example.com/new.jpg");

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        ResponseUserDTO response = userService.updateUser(1L, dto);

        assertThat(response).isNotNull();
        assertThat(sampleUser.getFullName()).isEqualTo("João Atualizado");
        assertThat(sampleUser.getEmail()).isEqualTo("joao@example.com");
        verify(userRepository, times(1)).save(sampleUser);
    }

    @Test
    @DisplayName("RN11 - Exclusão lógica de usuário desativa a conta e todos os seus serviços")
    void deleteUser_LogicalDeleteDeactivatesServices() {
        Service_ service = new Service_();
        service.setId(10L);
        service.setActive(true);
        service.setProvider(sampleUser);

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(serviceRequestRepository.existsActiveRequestsForUser(1L, ServiceRequestRepository.ACTIVE_STATUSES))
                .thenReturn(false);
        when(serviceRepository.findByProviderId(1L)).thenReturn(List.of(service));

        userService.deleteUser(1L, adminPrincipal);

        assertThat(sampleUser.getActive()).isFalse();
        assertThat(service.getActive()).isFalse();
        verify(userRepository, never()).delete(any());
        verify(serviceRepository, times(1)).saveAll(List.of(service));
    }

    @Test
    @DisplayName("RN10 - Não permite desativar usuário com ordens ativas")
    void deleteUser_WithActiveOrders_ThrowsBusinessRule() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(serviceRequestRepository.existsActiveRequestsForUser(1L, ServiceRequestRepository.ACTIVE_STATUSES))
                .thenReturn(true);

        assertThatThrownBy(() -> userService.deleteUser(1L, adminPrincipal))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ordens de serviço ativas");

        assertThat(sampleUser.getActive()).isTrue();
    }

    @Test
    @DisplayName("Não permite desativar a própria conta nem o último ADMIN")
    void deleteUser_OwnAccountOrLastAdmin_ThrowsBusinessRule() {
        when(userRepository.findById(99L)).thenReturn(Optional.of(adminUser));
        assertThatThrownBy(() -> userService.deleteUser(99L, adminPrincipal))
                .isInstanceOf(BusinessRuleException.class);

        User otherAdmin = new User();
        otherAdmin.setId(100L);
        otherAdmin.setRole(Role.ADMIN);
        otherAdmin.setActive(true);

        when(userRepository.findById(100L)).thenReturn(Optional.of(otherAdmin));
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> userService.deleteUser(100L, adminPrincipal))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("RN03 - ADMIN pode alterar papel de outro usuário e reativar conta")
    void updateRoleAndActive_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        ResponseUserDTO roleUpdated = userService.updateRole(1L, Role.CLIENT, adminPrincipal);
        assertThat(roleUpdated.getRole()).isEqualTo(Role.CLIENT);

        sampleUser.setActive(false);
        ResponseUserDTO reactivated = userService.updateActive(1L, true, adminPrincipal);
        assertThat(reactivated.getActive()).isTrue();
    }

    @Test
    @DisplayName("ADMIN não pode alterar papel da própria conta nem rebaixar último ADMIN")
    void updateRole_OwnAccountOrLastAdmin_ThrowsBusinessRule() {
        when(userRepository.findById(99L)).thenReturn(Optional.of(adminUser));
        assertThatThrownBy(() -> userService.updateRole(99L, Role.CLIENT, adminPrincipal))
                .isInstanceOf(BusinessRuleException.class);

        User otherAdmin = new User();
        otherAdmin.setId(100L);
        otherAdmin.setRole(Role.ADMIN);
        otherAdmin.setActive(true);
        when(userRepository.findById(100L)).thenReturn(Optional.of(otherAdmin));
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> userService.updateRole(100L, Role.CLIENT, adminPrincipal))
                .isInstanceOf(BusinessRuleException.class);
    }
}
