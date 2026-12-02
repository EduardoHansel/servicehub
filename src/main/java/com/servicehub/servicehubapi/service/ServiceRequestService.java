package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.request.CreateServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.ResponseServiceRequestDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.InvalidStatusTransitionException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.model.ServiceRequest.RequestStatus;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.ServiceRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.repository.UserRepository;
import com.servicehub.servicehubapi.security.SecurityExpressions;
import com.servicehub.servicehubapi.security.UserPrincipal;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.servicehub.servicehubapi.util.InputSanitizer.sanitize;

@Service
@Transactional
public class ServiceRequestService {

    public static final String TRANSITIONS_METRIC = "servicehub.service_requests.transitions";

    private final ServiceRequestRepository serviceRequestRepository;
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final MeterRegistry meterRegistry;

    public ServiceRequestService(ServiceRequestRepository serviceRequestRepository,
                                 ServiceRepository serviceRepository,
                                 UserRepository userRepository,
                                 MeterRegistry meterRegistry) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Abre uma nova ordem de serviço (CLIENT ou PROVIDER; ADMIN recebe 403).
     * Congela o preço do serviço no momento da contratação (RN06 e RN07).
     */
    @PreAuthorize(SecurityExpressions.CLIENT_OR_PROVIDER)
    public ResponseServiceRequestDTO create(CreateServiceRequestDTO dto, UserPrincipal actor) {
        Service_ service = serviceRepository.findById(dto.getServiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Serviço não encontrado: " + dto.getServiceId()));

        if (!Boolean.TRUE.equals(service.getActive())) {
            throw new BusinessRuleException("Não é possível contratar um serviço inativo.");
        }
        if (!Boolean.TRUE.equals(service.getProvider().getActive())) {
            throw new BusinessRuleException("O prestador deste serviço está inativo.");
        }
        if (Objects.equals(service.getProvider().getId(), actor.id())) {
            throw new BusinessRuleException("Você não pode contratar o próprio serviço.");
        }

        User client = userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado: " + actor.id()));

        ServiceRequest request = new ServiceRequest();
        request.setService(service);
        request.setClient(client);
        request.setStatus(RequestStatus.PENDING);
        request.setScheduledAt(dto.getScheduledAt());
        request.setNotes(sanitize(dto.getNotes()));
        request.setTotalPrice(service.getPrice());

        ServiceRequest saved = serviceRequestRepository.save(request);
        countTransition(RequestStatus.PENDING);
        return new ResponseServiceRequestDTO(saved);
    }

    /**
     * Lista ordens paginadas: usuário comum vê apenas onde é cliente ou prestador;
     * ADMIN vê todas (RN13).
     */
    @PreAuthorize(SecurityExpressions.AUTHENTICATED)
    @Transactional(readOnly = true)
    public Page<ResponseServiceRequestDTO> findAll(RequestStatus status,
                                                   String roleFilter,
                                                   UserPrincipal actor,
                                                   Pageable pageable) {
        String normalizedRole = normalizeRoleFilter(roleFilter);

        Specification<ServiceRequest> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (!actor.isAdmin()) {
                if ("client".equals(normalizedRole)) {
                    predicates.add(cb.equal(root.get("client").get("id"), actor.id()));
                } else if ("provider".equals(normalizedRole)) {
                    predicates.add(cb.equal(root.get("service").get("provider").get("id"), actor.id()));
                } else {
                    predicates.add(cb.or(
                            cb.equal(root.get("client").get("id"), actor.id()),
                            cb.equal(root.get("service").get("provider").get("id"), actor.id())
                    ));
                }
            } else if ("client".equals(normalizedRole)) {
                predicates.add(cb.equal(root.get("client").get("id"), actor.id()));
            } else if ("provider".equals(normalizedRole)) {
                predicates.add(cb.equal(root.get("service").get("provider").get("id"), actor.id()));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        return serviceRequestRepository.findAll(spec, pageable).map(ResponseServiceRequestDTO::new);
    }

    /**
     * Busca ordem por ID: somente cliente da ordem, prestador do serviço ou ADMIN (RN13).
     */
    @PreAuthorize(SecurityExpressions.AUTHENTICATED)
    @Transactional(readOnly = true)
    public ResponseServiceRequestDTO findById(Long id, UserPrincipal actor) {
        ServiceRequest order = getOrder(id);
        if (!isParticipantOrAdmin(order, actor)) {
            throw new AccessDeniedException("Você não tem permissão para visualizar esta ordem de serviço.");
        }
        return new ResponseServiceRequestDTO(order);
    }

    /**
     * Executa a máquina de estados da ordem de serviço (Seção 4 / RN08).
     * Pessoas sem relação com a ordem recebem 403 antes mesmo de a transição ser avaliada.
     */
    @PreAuthorize(SecurityExpressions.AUTHENTICATED)
    public ResponseServiceRequestDTO updateStatus(Long id, RequestStatus targetStatus, UserPrincipal actor) {
        ServiceRequest order = getOrder(id);

        boolean isAdmin = actor.isAdmin();
        boolean isClient = Objects.equals(order.getClient().getId(), actor.id());
        boolean isProvider = Objects.equals(order.getService().getProvider().getId(), actor.id());

        if (!isAdmin && !isClient && !isProvider) {
            throw new AccessDeniedException("Você não tem permissão para alterar esta ordem de serviço.");
        }

        RequestStatus current = order.getStatus();
        boolean providerOnlyTransition = switch (current) {
            case PENDING -> switch (targetStatus) {
                case ACCEPTED -> true;
                case CANCELLED -> false;
                default -> throw invalidTransition(current, targetStatus);
            };
            case ACCEPTED -> switch (targetStatus) {
                case IN_PROGRESS -> true;
                case CANCELLED -> false;
                default -> throw invalidTransition(current, targetStatus);
            };
            case IN_PROGRESS -> switch (targetStatus) {
                case COMPLETED -> true;
                default -> throw invalidTransition(current, targetStatus);
            };
            case COMPLETED, CANCELLED -> throw invalidTransition(current, targetStatus);
        };

        if (providerOnlyTransition && !isProvider && !isAdmin) {
            throw new AccessDeniedException("Apenas o prestador dono do serviço ou ADMIN pode executar esta transição.");
        }

        order.setStatus(targetStatus);
        ServiceRequest saved = serviceRequestRepository.save(order);
        countTransition(targetStatus);
        return new ResponseServiceRequestDTO(saved);
    }

    private void countTransition(RequestStatus to) {
        meterRegistry.counter(TRANSITIONS_METRIC, "to", to.name()).increment();
    }

    private static InvalidStatusTransitionException invalidTransition(RequestStatus current, RequestStatus target) {
        return new InvalidStatusTransitionException(
                "Não é possível mudar de " + current + " para " + target + ".");
    }

    private static boolean isParticipantOrAdmin(ServiceRequest order, UserPrincipal actor) {
        return actor.isAdmin()
                || Objects.equals(order.getClient().getId(), actor.id())
                || Objects.equals(order.getService().getProvider().getId(), actor.id());
    }

    private static String normalizeRoleFilter(String roleFilter) {
        if (!StringUtils.hasText(roleFilter)) {
            return null;
        }
        String normalized = roleFilter.strip().toLowerCase();
        if (!"client".equals(normalized) && !"provider".equals(normalized)) {
            throw new IllegalArgumentException("Filtro role inválido: use 'client' ou 'provider'.");
        }
        return normalized;
    }

    private ServiceRequest getOrder(Long id) {
        return serviceRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ordem de serviço não encontrada: " + id));
    }
}
