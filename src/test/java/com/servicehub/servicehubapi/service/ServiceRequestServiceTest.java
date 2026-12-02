package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.request.CreateServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.ResponseServiceRequestDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.InvalidStatusTransitionException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.model.ServiceRequest.RequestStatus;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.ServiceRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.repository.UserRepository;
import com.servicehub.servicehubapi.security.UserPrincipal;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários - ServiceRequestService")
class ServiceRequestServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private UserRepository userRepository;

    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private ServiceRequestService serviceRequestService;

    private User provider;
    private User client;
    private Service_ activeService;
    private ServiceRequest sampleOrder;
    private UserPrincipal providerPrincipal;
    private UserPrincipal clientPrincipal;
    private UserPrincipal strangerPrincipal;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        provider = new User();
        provider.setId(7L);
        provider.setFullName("Maria Silva");
        provider.setEmail("maria@email.com");
        provider.setRole(Role.PROVIDER);
        provider.setActive(true);

        client = new User();
        client.setId(9L);
        client.setFullName("João Pereira");
        client.setEmail("joao@email.com");
        client.setRole(Role.CLIENT);
        client.setActive(true);

        activeService = new Service_();
        activeService.setId(12L);
        activeService.setTitle("Instalação elétrica residencial");
        activeService.setPrice(new BigDecimal("150.00"));
        activeService.setCategory(Service_.ServiceCategory.ELETRICA);
        activeService.setProvider(provider);
        activeService.setActive(true);

        sampleOrder = new ServiceRequest();
        sampleOrder.setId(31L);
        sampleOrder.setService(activeService);
        sampleOrder.setClient(client);
        sampleOrder.setStatus(RequestStatus.PENDING);
        sampleOrder.setTotalPrice(new BigDecimal("150.00"));

        providerPrincipal = UserPrincipal.from(provider);
        clientPrincipal = UserPrincipal.from(client);
        strangerPrincipal = UserPrincipal.fromToken(55L, "estranho@email.com", Role.CLIENT);
        adminPrincipal = UserPrincipal.fromToken(1L, "admin@servicehub.com", Role.ADMIN);
    }

    @Test
    @DisplayName("RN06/RN07 - Deve criar ordem com status PENDING e congelar totalPrice")
    void createOrder_SuccessAndFreezesPrice() {
        CreateServiceRequestDTO dto = new CreateServiceRequestDTO();
        dto.setServiceId(12L);
        dto.setScheduledAt(LocalDateTime.now().plusDays(2));
        dto.setNotes("Apartamento <b>302</b>");

        when(serviceRepository.findById(12L)).thenReturn(Optional.of(activeService));
        when(userRepository.findById(9L)).thenReturn(Optional.of(client));
        when(serviceRequestRepository.save(any(ServiceRequest.class))).thenAnswer(i -> {
            ServiceRequest sr = i.getArgument(0);
            sr.setId(31L);
            return sr;
        });

        ResponseServiceRequestDTO created = serviceRequestService.create(dto, clientPrincipal);

        assertThat(created.getId()).isEqualTo(31L);
        assertThat(created.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(created.getTotalPrice()).isEqualByComparingTo("150.00");
        assertThat(created.getNotes()).isEqualTo("Apartamento &lt;b&gt;302&lt;/b&gt;");

        // Se o serviço for reajustado depois, a ordem criada mantém 150.00
        activeService.setPrice(new BigDecimal("300.00"));
        assertThat(created.getTotalPrice()).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("RN06 - Não permite contratar serviço inativo nem o próprio serviço (409)")
    void createOrder_InactiveOrSelfService_Throws409() {
        CreateServiceRequestDTO dto = new CreateServiceRequestDTO();
        dto.setServiceId(12L);

        // Próprio serviço
        when(serviceRepository.findById(12L)).thenReturn(Optional.of(activeService));
        assertThatThrownBy(() -> serviceRequestService.create(dto, providerPrincipal))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("próprio serviço");

        // Serviço inativo
        activeService.setActive(false);
        assertThatThrownBy(() -> serviceRequestService.create(dto, clientPrincipal))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("serviço inativo");

        // Prestador inativo
        activeService.setActive(true);
        provider.setActive(false);
        assertThatThrownBy(() -> serviceRequestService.create(dto, clientPrincipal))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("prestador");
    }

    @Test
    @DisplayName("RN08 - Transições válidas pelo prestador dono: PENDING->ACCEPTED->IN_PROGRESS->COMPLETED")
    void updateStatus_ProviderLifecycle_Success() {
        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(sampleOrder));
        when(serviceRequestRepository.save(any(ServiceRequest.class))).thenAnswer(i -> i.getArgument(0));

        ResponseServiceRequestDTO accepted = serviceRequestService.updateStatus(31L, RequestStatus.ACCEPTED, providerPrincipal);
        assertThat(accepted.getStatus()).isEqualTo(RequestStatus.ACCEPTED);

        ResponseServiceRequestDTO inProgress = serviceRequestService.updateStatus(31L, RequestStatus.IN_PROGRESS, providerPrincipal);
        assertThat(inProgress.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);

        ResponseServiceRequestDTO completed = serviceRequestService.updateStatus(31L, RequestStatus.COMPLETED, providerPrincipal);
        assertThat(completed.getStatus()).isEqualTo(RequestStatus.COMPLETED);
        assertThat(meterRegistry.get(ServiceRequestService.TRANSITIONS_METRIC).tag("to", "COMPLETED").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("RN08 - Cliente e prestador podem cancelar em PENDING ou ACCEPTED; ADMIN executa qualquer transição válida")
    void updateStatus_CancellationsAndAdmin_Success() {
        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(sampleOrder));
        when(serviceRequestRepository.save(any(ServiceRequest.class))).thenAnswer(i -> i.getArgument(0));

        // Cliente cancela em PENDING
        ResponseServiceRequestDTO cancelledPending = serviceRequestService.updateStatus(31L, RequestStatus.CANCELLED, clientPrincipal);
        assertThat(cancelledPending.getStatus()).isEqualTo(RequestStatus.CANCELLED);

        // ADMIN aceita e prestador cancela em ACCEPTED
        sampleOrder.setStatus(RequestStatus.PENDING);
        assertThat(serviceRequestService.updateStatus(31L, RequestStatus.ACCEPTED, adminPrincipal).getStatus())
                .isEqualTo(RequestStatus.ACCEPTED);
        assertThat(serviceRequestService.updateStatus(31L, RequestStatus.CANCELLED, providerPrincipal).getStatus())
                .isEqualTo(RequestStatus.CANCELLED);
    }

    @Test
    @DisplayName("RN08 - Pessoa sem relação com a ordem recebe 403 antes mesmo de avaliar a transição")
    void updateStatus_Stranger_Receives403BeforeTransitionEvaluation() {
        sampleOrder.setStatus(RequestStatus.COMPLETED);
        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(sampleOrder));

        // Mesmo tentando transição inválida (COMPLETED -> PENDING), estranho recebe 403!
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.PENDING, strangerPrincipal))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("RN08 - Cliente não pode aceitar/iniciar/concluir ordem (403); transições proibidas retornam 409")
    void updateStatus_InvalidActorOrInvalidTransition() {
        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(sampleOrder));

        // Cliente tentando aceitar PENDING -> ACCEPTED -> 403
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.ACCEPTED, clientPrincipal))
                .isInstanceOf(AccessDeniedException.class);

        // Transição inválida PENDING -> COMPLETED -> 409
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.COMPLETED, providerPrincipal))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("PENDING para COMPLETED");

        // Transição a partir de COMPLETED -> 409
        sampleOrder.setStatus(RequestStatus.COMPLETED);
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.PENDING, providerPrincipal))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("COMPLETED para PENDING");

        // Transição a partir de IN_PROGRESS -> CANCELLED -> 409
        sampleOrder.setStatus(RequestStatus.IN_PROGRESS);
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.CANCELLED, clientPrincipal))
                .isInstanceOf(InvalidStatusTransitionException.class);

        // Transição inválida ACCEPTED -> COMPLETED -> 409
        sampleOrder.setStatus(RequestStatus.ACCEPTED);
        assertThatThrownBy(() -> serviceRequestService.updateStatus(31L, RequestStatus.COMPLETED, providerPrincipal))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    @DisplayName("RN13 - Usuário só visualiza ordem se for participante ou ADMIN")
    @SuppressWarnings("unchecked")
    void findByIdAndFindAll_RespectsOwnership() {
        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(sampleOrder));
        when(serviceRequestRepository.findById(999L)).thenReturn(Optional.empty());

        assertThat(serviceRequestService.findById(31L, clientPrincipal).getId()).isEqualTo(31L);
        assertThat(serviceRequestService.findById(31L, providerPrincipal).getId()).isEqualTo(31L);
        assertThat(serviceRequestService.findById(31L, adminPrincipal).getId()).isEqualTo(31L);

        assertThatThrownBy(() -> serviceRequestService.findById(31L, strangerPrincipal))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> serviceRequestService.findById(999L, adminPrincipal))
                .isInstanceOf(ResourceNotFoundException.class);

        Pageable pageable = PageRequest.of(0, 20);
        when(serviceRequestRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(sampleOrder)));
        Page<ResponseServiceRequestDTO> page = serviceRequestService.findAll(RequestStatus.PENDING, "client", clientPrincipal, pageable);
        assertThat(page.getContent()).hasSize(1);
    }
}
