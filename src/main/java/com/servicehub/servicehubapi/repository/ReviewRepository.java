package com.servicehub.servicehubapi.repository;

import com.servicehub.servicehubapi.model.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByServiceRequestId(Long requestId);

    @Override
    @EntityGraph(attributePaths = {"serviceRequest", "serviceRequest.service", "reviewer"})
    Optional<Review> findById(Long id);

    @EntityGraph(attributePaths = {"serviceRequest", "serviceRequest.service", "reviewer"})
    @Query("SELECT r FROM Review r WHERE r.serviceRequest.service.id = :serviceId")
    Page<Review> findByServiceId(@Param("serviceId") Long serviceId, Pageable pageable);
}
