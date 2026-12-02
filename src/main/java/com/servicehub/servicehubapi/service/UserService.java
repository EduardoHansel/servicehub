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
import com.servicehub.servicehubapi.security.SecurityExpressions;
import com.servicehub.servicehubapi.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.servicehub.servicehubapi.util.InputSanitizer.sanitize;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final ServiceRepository serviceRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       ServiceRepository serviceRepository,
                       ServiceRequestRepository serviceRequestRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.serviceRepository = serviceRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Cadastro público. Senha armazenada com BCrypt; textos livres sanitizados contra XSS. */
    public ResponseUserDTO createUser(CreateUserDTO dto) {
        String email = normalizeEmail(dto.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAreadyExistsException("Email já cadastrado.");
        }

        User user = new User();
        user.setFullName(sanitize(dto.getFullName()));
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        user.setPhone(dto.getPhone() != null ? dto.getPhone().strip() : null);
        user.setBio(sanitize(dto.getBio()));
        user.setAvatarUrl(dto.getAvatarUrl() != null ? dto.getAvatarUrl().strip() : null);
        // ADMIN nunca é atribuído no cadastro público (RN03)
        user.setRole(dto.getRole() == Role.PROVIDER ? Role.PROVIDER : Role.CLIENT);
        user.setActive(true);

        User savedUser = userRepository.save(user);
        return new ResponseUserDTO(savedUser);
    }

    /** Listagem completa de usuários: somente ADMIN, sempre paginada. */
    @PreAuthorize(SecurityExpressions.ADMIN)
    @Transactional(readOnly = true)
    public Page<ResponseUserDTO> findAll(Pageable pageable) {
        return userRepository.findAll(pageable).map(ResponseUserDTO::new);
    }

    /** O próprio usuário ou ADMIN (RN13 / prevenção de BOLA). */
    @PreAuthorize(SecurityExpressions.ADMIN_OR_SELF)
    @Transactional(readOnly = true)
    public ResponseUserDTO findById(Long id) {
        return new ResponseUserDTO(getUser(id));
    }

    /** Altera somente nome, telefone, bio e avatar (o próprio ou ADMIN). */
    @PreAuthorize(SecurityExpressions.ADMIN_OR_SELF)
    public ResponseUserDTO updateUser(Long id, UpdateUserDTO dto) {
        User user = getUser(id);

        user.setFullName(sanitize(dto.getFullName()));
        user.setPhone(dto.getPhone() != null ? dto.getPhone().strip() : null);
        user.setBio(sanitize(dto.getBio()));
        user.setAvatarUrl(dto.getAvatarUrl() != null ? dto.getAvatarUrl().strip() : null);

        User savedUser = userRepository.save(user);
        return new ResponseUserDTO(savedUser);
    }

    /** Exclusão lógica de usuário (somente ADMIN), desativando seus serviços (RN10 e RN11). */
    @PreAuthorize(SecurityExpressions.ADMIN)
    public void deleteUser(Long id, UserPrincipal actor) {
        User user = getUser(id);
        deactivateUser(user, actor);
    }

    /** Altera o papel de um usuário (somente ADMIN; bloqueia própria conta e último ADMIN). */
    @PreAuthorize(SecurityExpressions.ADMIN)
    public ResponseUserDTO updateRole(Long id, Role newRole, UserPrincipal actor) {
        User user = getUser(id);
        if (Objects.equals(id, actor.id())) {
            throw new BusinessRuleException("Não é possível alterar o papel da própria conta.");
        }
        if (user.getRole() == Role.ADMIN && newRole != Role.ADMIN
                && Boolean.TRUE.equals(user.getActive())
                && userRepository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessRuleException("Não é possível rebaixar o último administrador ativo.");
        }
        user.setRole(newRole);
        return new ResponseUserDTO(userRepository.save(user));
    }

    /** Ativa ou desativa um usuário (somente ADMIN; desativação aplica regras do DELETE). */
    @PreAuthorize(SecurityExpressions.ADMIN)
    public ResponseUserDTO updateActive(Long id, boolean active, UserPrincipal actor) {
        User user = getUser(id);
        if (!active) {
            deactivateUser(user, actor);
            return new ResponseUserDTO(user);
        }
        user.setActive(true);
        return new ResponseUserDTO(userRepository.save(user));
    }

    private void deactivateUser(User user, UserPrincipal actor) {
        if (Objects.equals(user.getId(), actor.id())) {
            throw new BusinessRuleException("Não é possível desativar a própria conta.");
        }
        if (user.getRole() == Role.ADMIN
                && Boolean.TRUE.equals(user.getActive())
                && userRepository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessRuleException("Não é possível desativar o último administrador ativo.");
        }
        if (serviceRequestRepository.existsActiveRequestsForUser(user.getId(), ServiceRequestRepository.ACTIVE_STATUSES)) {
            throw new BusinessRuleException("Não é possível desativar usuário com ordens de serviço ativas.");
        }

        user.setActive(false);
        userRepository.save(user);

        // RN11: Desativar um usuário desativa os serviços dele
        List<Service_> services = serviceRepository.findByProviderId(user.getId());
        List<Service_> toDeactivate = services.stream()
                .filter(s -> Boolean.TRUE.equals(s.getActive()))
                .peek(s -> s.setActive(false))
                .toList();
        if (!toDeactivate.isEmpty()) {
            serviceRepository.saveAll(toDeactivate);
        }
    }

    private User getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado: " + id));
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
