package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.review.CreateReviewDTO;
import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Review;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.repository.ReviewRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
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
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários - ReviewService")
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private ServiceService serviceService;

    @InjectMocks
    private ReviewService reviewService;

    private User client;
    private Service_ service;
    private ServiceRequest completedOrder;
    private UserPrincipal clientPrincipal;
    private UserPrincipal providerPrincipal;

    @BeforeEach
    void setUp() {
        User provider = new User();
        provider.setId(7L);
        provider.setFullName("Maria");
        provider.setRole(Role.PROVIDER);

        client = new User();
        client.setId(9L);
        client.setFullName("João");
        client.setRole(Role.CLIENT);

        service = new Service_();
        service.setId(12L);
        service.setProvider(provider);
        service.setActive(true);

        completedOrder = new ServiceRequest();
        completedOrder.setId(31L);
        completedOrder.setService(service);
        completedOrder.setClient(client);
        completedOrder.setStatus(ServiceRequest.RequestStatus.COMPLETED);

        clientPrincipal = UserPrincipal.from(client);
        providerPrincipal = UserPrincipal.from(provider);
    }

    @Test
    @DisplayName("RN09 - Cliente da ordem avalia ordem COMPLETED uma única vez com sucesso")
    void createReview_Success() {
        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setRating(5);
        dto.setComment("Excelente <script>x</script>");

        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(completedOrder));
        when(reviewRepository.existsByServiceRequestId(31L)).thenReturn(false);
        when(reviewRepository.save(any(Review.class))).thenAnswer(i -> {
            Review r = i.getArgument(0);
            r.setId(4L);
            return r;
        });

        ResponseReviewDTO response = reviewService.create(31L, dto, clientPrincipal);

        assertThat(response.getId()).isEqualTo(4L);
        assertThat(response.getRating()).isEqualTo((short) 5);
        assertThat(response.getComment()).contains("&lt;script&gt;");
    }

    @Test
    @DisplayName("RN09 - Outro usuário não pode avaliar ordem (403); ordem não COMPLETED ou já avaliada retorna 409")
    void createReview_Violations() {
        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setRating(5);

        when(serviceRequestRepository.findById(31L)).thenReturn(Optional.of(completedOrder));

        // Prestador tentando avaliar -> 403
        assertThatThrownBy(() -> reviewService.create(31L, dto, providerPrincipal))
                .isInstanceOf(AccessDeniedException.class);

        // Ordem não concluída -> 409
        completedOrder.setStatus(ServiceRequest.RequestStatus.IN_PROGRESS);
        assertThatThrownBy(() -> reviewService.create(31L, dto, clientPrincipal))
                .isInstanceOf(BusinessRuleException.class);

        // Já avaliada -> 409
        completedOrder.setStatus(ServiceRequest.RequestStatus.COMPLETED);
        when(reviewRepository.existsByServiceRequestId(31L)).thenReturn(true);
        assertThatThrownBy(() -> reviewService.create(31L, dto, clientPrincipal))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("Deve buscar avaliação por ID e listar avaliações do serviço")
    void findByIdAndServiceId_Success() {
        Review review = new Review();
        review.setId(4L);
        review.setServiceRequest(completedOrder);
        review.setReviewer(client);
        review.setRating((short) 5);

        when(reviewRepository.findById(4L)).thenReturn(Optional.of(review));
        when(reviewRepository.findById(999L)).thenReturn(Optional.empty());
        when(serviceService.getVisibleService(12L, null)).thenReturn(service);
        when(reviewRepository.findByServiceId(12L, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(review)));

        assertThat(reviewService.findById(4L).getId()).isEqualTo(4L);
        assertThatThrownBy(() -> reviewService.findById(999L)).isInstanceOf(ResourceNotFoundException.class);

        Page<ResponseReviewDTO> page = reviewService.findByServiceId(12L, null, PageRequest.of(0, 20));
        assertThat(page.getContent()).hasSize(1);
    }
}
