package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.service.CreateServiceDTO;
import com.servicehub.servicehubapi.dto.service.ResponseServiceDTO;
import com.servicehub.servicehubapi.dto.service.UpdateServiceDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.ServiceRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.repository.UserRepository;
import com.servicehub.servicehubapi.security.SecurityExpressions;
import com.servicehub.servicehubapi.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.servicehub.servicehubapi.util.InputSanitizer.sanitize;

@Service
@Transactional
public class ServiceService {

    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final ServiceRequestRepository serviceRequestRepository;

    public ServiceService(ServiceRepository serviceRepository,
                          UserRepository userRepository,
                          ServiceRequestRepository serviceRequestRepository) {
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.serviceRequestRepository = serviceRequestRepository;
    }

    /**
     * Somente PROVIDER cadastra serviço; o prestador é sempre o usuário do token (RN04).
     */
    @PreAuthorize(SecurityExpressions.PROVIDER)
    public ResponseServiceDTO createService(CreateServiceDTO dto, UserPrincipal actor) {
        User provider = userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado: " + actor.id()));

        Service_ service = new Service_();
        service.setTitle(sanitize(dto.getTitle()));
        service.setDescription(sanitize(dto.getDescription()));
        service.setPrice(dto.getPrice());
        service.setCategory(dto.getCategory());
        service.setProvider(provider);
        service.setActive(true);

        Service_ createdService = serviceRepository.save(service);
        return new ResponseServiceDTO(createdService);
    }

    @Transactional(readOnly = true)
    public Page<ResponseServiceDTO> findAll(Pageable pageable) {
        return findAll(null, null, null, null, null, pageable);
    }

    /**
     * Catálogo público: retorna apenas serviços ativos com filtros opcionais parametrizados (RN12).
     */
    @Transactional(readOnly = true)
    public Page<ResponseServiceDTO> findAll(Service_.ServiceCategory category,
                                            Long providerId,
                                            BigDecimal minPrice,
                                            BigDecimal maxPrice,
                                            String q,
                                            Pageable pageable) {
        Specification<Service_> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("active")));

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (providerId != null) {
                predicates.add(cb.equal(root.get("provider").get("id"), providerId));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (StringUtils.hasText(q)) {
                String pattern = "%" + q.strip().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        return serviceRepository.findAll(spec, pageable).map(ResponseServiceDTO::new);
    }

    /**
     * Busca pública por ID. Serviços inativos respondem 404 para o público,
     * mas permanecem visíveis para o dono e para o ADMIN (RN12).
     */
    @Transactional(readOnly = true)
    public ResponseServiceDTO findById(long id, UserPrincipal actor) {
        return new ResponseServiceDTO(getVisibleService(id, actor));
    }

    /** Somente o provedor dono do serviço ou ADMIN (RN05 / prevenção de BOLA). */
    @PreAuthorize(SecurityExpressions.ADMIN_OR_PROVIDER)
    public ResponseServiceDTO updateService(long id, UpdateServiceDTO dto, UserPrincipal actor) {
        Service_ service = getService(id);
        assertCanModify(service, actor);

        if (Boolean.FALSE.equals(dto.getActive())) {
            assertNoActiveOrders(id);
        }

        service.setTitle(sanitize(dto.getTitle()));
        service.setDescription(sanitize(dto.getDescription()));
        service.setPrice(dto.getPrice());
        service.setCategory(dto.getCategory());
        if (dto.getActive() != null) {
            service.setActive(dto.getActive());
        }

        Service_ savedService = serviceRepository.save(service);
        return new ResponseServiceDTO(savedService);
    }

    /** Exclusão lógica do serviço (somente dono ou ADMIN), bloqueada se houver ordens ativas (RN05 e RN10). */
    @PreAuthorize(SecurityExpressions.ADMIN_OR_PROVIDER)
    public void deleteService(long id, UserPrincipal actor) {
        Service_ service = getService(id);
        assertCanModify(service, actor);
        assertNoActiveOrders(id);

        service.setActive(false);
        serviceRepository.save(service);
    }

    @Transactional(readOnly = true)
    public Service_ getVisibleService(long id, UserPrincipal actor) {
        Service_ service = getService(id);
        if (!Boolean.TRUE.equals(service.getActive()) && !canSeeInactive(service, actor)) {
            throw new ResourceNotFoundException("Serviço não encontrado: " + id);
        }
        return service;
    }

    private static boolean canSeeInactive(Service_ service, UserPrincipal actor) {
        return actor != null && (actor.isAdmin() || Objects.equals(service.getProvider().getId(), actor.id()));
    }

    private void assertCanModify(Service_ service, UserPrincipal actor) {
        if (!actor.isAdmin() && !Objects.equals(service.getProvider().getId(), actor.id())) {
            throw new AccessDeniedException("Você só pode alterar serviços que você oferece.");
        }
    }

    private void assertNoActiveOrders(long serviceId) {
        if (serviceRequestRepository.existsByServiceIdAndStatusIn(serviceId, ServiceRequestRepository.ACTIVE_STATUSES)) {
            throw new BusinessRuleException("Não é possível desativar serviço com ordens de serviço ativas.");
        }
    }

    private Service_ getService(long id) {
        return serviceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Serviço não encontrado: " + id));
    }
}
