package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.service.CreateServiceDTO;
import com.servicehub.servicehubapi.dto.service.ResponseServiceDTO;
import com.servicehub.servicehubapi.dto.service.UpdateServiceDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários - ServiceService")
class ServiceServiceTest {

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @InjectMocks
    private ServiceService serviceService;

    private User providerUser;
    private Service_ sampleService;
    private UserPrincipal providerPrincipal;
    private UserPrincipal adminPrincipal;
    private UserPrincipal anotherProviderPrincipal;

    @BeforeEach
    void setUp() {
        providerUser = new User();
        providerUser.setId(10L);
        providerUser.setFullName("Carlos Prestador");
        providerUser.setEmail("carlos@example.com");
        providerUser.setRole(Role.PROVIDER);
        providerUser.setActive(true);

        sampleService = new Service_();
        sampleService.setId(100L);
        sampleService.setTitle("Instalação Elétrica");
        sampleService.setDescription("Serviço de instalação");
        sampleService.setPrice(new BigDecimal("250.00"));
        sampleService.setCategory(Service_.ServiceCategory.ELETRICA);
        sampleService.setProvider(providerUser);
        sampleService.setActive(true);

        providerPrincipal = UserPrincipal.from(providerUser);
        adminPrincipal = UserPrincipal.fromToken(999L, "admin@servicehub.com", Role.ADMIN);
        anotherProviderPrincipal = UserPrincipal.fromToken(30L, "outro@example.com", Role.PROVIDER);
    }

    @Test
    @DisplayName("RN04 - Deve criar serviço vinculando sempre o prestador autenticado no token")
    void createService_Success() {
        CreateServiceDTO dto = new CreateServiceDTO();
        dto.setTitle("Conserto Elétrico");
        dto.setDescription("Descrição");
        dto.setPrice(new BigDecimal("150.00"));
        dto.setCategory(Service_.ServiceCategory.ELETRICA);

        when(userRepository.findById(10L)).thenReturn(Optional.of(providerUser));
        when(serviceRepository.save(any(Service_.class))).thenAnswer(i -> {
            Service_ s = i.getArgument(0);
            s.setId(101L);
            return s;
        });

        ResponseServiceDTO response = serviceService.createService(dto, providerPrincipal);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(101L);
        assertThat(response.getProviderId()).isEqualTo(10L);
        assertThat(response.getProviderName()).isEqualTo("Carlos Prestador");
        verify(serviceRepository, times(1)).save(any(Service_.class));
    }

    @Test
    @DisplayName("RN12 - Deve listar apenas serviços ativos de forma paginada")
    @SuppressWarnings("unchecked")
    void findAll_ReturnsPage() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Service_> page = new PageImpl<>(List.of(sampleService), pageable, 1);
        when(serviceRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);

        Page<ResponseServiceDTO> result = serviceService.findAll(
                Service_.ServiceCategory.ELETRICA, 10L, new BigDecimal("100.00"), new BigDecimal("300.00"),
                "elétrica", pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getTitle()).isEqualTo("Instalação Elétrica");
    }

    @Test
    @DisplayName("RN12 - Serviço inativo responde 404 para o público, mas fica visível ao dono e ao ADMIN")
    void findById_InactiveVisibility() {
        sampleService.setActive(false);
        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));

        assertThatThrownBy(() -> serviceService.findById(100L, null))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> serviceService.findById(100L, anotherProviderPrincipal))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(serviceService.findById(100L, providerPrincipal).getId()).isEqualTo(100L);
        assertThat(serviceService.findById(100L, adminPrincipal).getId()).isEqualTo(100L);
    }

    @Test
    @DisplayName("RN05 - Proprietário e ADMIN conseguem atualizar serviço")
    void updateService_Success_ByOwner() {
        UpdateServiceDTO dto = new UpdateServiceDTO();
        dto.setTitle("Título Novo");
        dto.setDescription("Descrição Nova");
        dto.setPrice(new BigDecimal("300.00"));
        dto.setCategory(Service_.ServiceCategory.MANUTENCAO);
        dto.setActive(true);

        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));
        when(serviceRepository.save(any(Service_.class))).thenReturn(sampleService);

        ResponseServiceDTO response = serviceService.updateService(100L, dto, providerPrincipal);

        assertThat(response).isNotNull();
        assertThat(sampleService.getTitle()).isEqualTo("Título Novo");
        verify(serviceRepository, times(1)).save(sampleService);
    }

    @Test
    @DisplayName("RN05 - Outro prestador não pode alterar serviço alheio (403)")
    void updateService_ThrowsAccessDenied_WhenNotOwner() {
        UpdateServiceDTO dto = new UpdateServiceDTO();
        dto.setTitle("Invasão");
        dto.setPrice(new BigDecimal("1.00"));
        dto.setCategory(Service_.ServiceCategory.ELETRICA);
        dto.setActive(true);

        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));

        assertThatThrownBy(() -> serviceService.updateService(100L, dto, anotherProviderPrincipal))
                .isInstanceOf(AccessDeniedException.class);

        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("RN10 - Não permite desativar serviço via PUT quando há ordens ativas (409)")
    void updateService_DeactivateWithActiveOrders_Throws409() {
        UpdateServiceDTO dto = new UpdateServiceDTO();
        dto.setTitle("Título");
        dto.setPrice(new BigDecimal("100.00"));
        dto.setCategory(Service_.ServiceCategory.ELETRICA);
        dto.setActive(false);

        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));
        when(serviceRequestRepository.existsByServiceIdAndStatusIn(100L, ServiceRequestRepository.ACTIVE_STATUSES))
                .thenReturn(true);

        assertThatThrownBy(() -> serviceService.updateService(100L, dto, providerPrincipal))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("RN05/RN10 - Exclusão lógica de serviço pelo dono funciona quando não há ordens ativas")
    void deleteService_Success_ByOwner() {
        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));
        when(serviceRequestRepository.existsByServiceIdAndStatusIn(100L, ServiceRequestRepository.ACTIVE_STATUSES))
                .thenReturn(false);

        serviceService.deleteService(100L, providerPrincipal);

        assertThat(sampleService.getActive()).isFalse();
        verify(serviceRepository, never()).delete(any(Service_.class));
        verify(serviceRepository, times(1)).save(sampleService);
    }

    @Test
    @DisplayName("RN10 - Não permite excluir serviço com ordens ativas (409)")
    void deleteService_WithActiveOrders_Throws409() {
        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));
        when(serviceRequestRepository.existsByServiceIdAndStatusIn(100L, ServiceRequestRepository.ACTIVE_STATUSES))
                .thenReturn(true);

        assertThatThrownBy(() -> serviceService.deleteService(100L, providerPrincipal))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("RN05 - Não proprietário não pode excluir serviço (403)")
    void deleteService_ThrowsAccessDenied_WhenNotOwner() {
        when(serviceRepository.findById(100L)).thenReturn(Optional.of(sampleService));

        assertThatThrownBy(() -> serviceService.deleteService(100L, anotherProviderPrincipal))
                .isInstanceOf(AccessDeniedException.class);
    }
}
