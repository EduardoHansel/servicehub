package com.servicehub.servicehubapi.service;

import com.servicehub.servicehubapi.dto.review.CreateReviewDTO;
import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.exception.BusinessRuleException;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Review;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.repository.ReviewRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.security.SecurityExpressions;
import com.servicehub.servicehubapi.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

import static com.servicehub.servicehubapi.util.InputSanitizer.sanitize;

@Service
@Transactional
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final ServiceService serviceService;

    public ReviewService(ReviewRepository reviewRepository,
                         ServiceRequestRepository serviceRequestRepository,
                         ServiceService serviceService) {
        this.reviewRepository = reviewRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.serviceService = serviceService;
    }

    /**
     * Cria uma avaliação para uma ordem concluída (RN09):
     * apenas o cliente da ordem, somente após COMPLETED, uma única vez.
     */
    @PreAuthorize(SecurityExpressions.AUTHENTICATED)
    public ResponseReviewDTO create(Long requestId, CreateReviewDTO dto, UserPrincipal actor) {
        ServiceRequest order = serviceRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ordem de serviço não encontrada: " + requestId));

        if (!Objects.equals(order.getClient().getId(), actor.id())) {
            throw new AccessDeniedException("Apenas o cliente que abriu a ordem pode avaliá-la.");
        }
        if (order.getStatus() != ServiceRequest.RequestStatus.COMPLETED) {
            throw new BusinessRuleException("Só é possível avaliar ordens concluídas (COMPLETED).");
        }
        if (reviewRepository.existsByServiceRequestId(requestId)) {
            throw new BusinessRuleException("Esta ordem de serviço já foi avaliada.");
        }

        Review review = new Review();
        review.setServiceRequest(order);
        review.setReviewer(order.getClient());
        review.setRating(dto.getRating().shortValue());
        review.setComment(sanitize(dto.getComment()));

        return new ResponseReviewDTO(reviewRepository.save(review));
    }

    /** Busca pública de avaliação por ID. */
    @Transactional(readOnly = true)
    public ResponseReviewDTO findById(Long id) {
        Review review = reviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Avaliação não encontrada: " + id));
        return new ResponseReviewDTO(review);
    }

    /** Listagem pública paginada das avaliações de um serviço visível. */
    @Transactional(readOnly = true)
    public Page<ResponseReviewDTO> findByServiceId(Long serviceId, UserPrincipal actor, Pageable pageable) {
        serviceService.getVisibleService(serviceId, actor);
        return reviewRepository.findByServiceId(serviceId, pageable).map(ResponseReviewDTO::new);
    }
}
