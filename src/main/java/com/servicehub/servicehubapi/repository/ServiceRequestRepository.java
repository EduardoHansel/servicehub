package com.servicehub.servicehubapi.repository;

import com.servicehub.servicehubapi.model.ServiceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceRequestRepository
        extends JpaRepository<ServiceRequest, Long>, JpaSpecificationExecutor<ServiceRequest> {

    List<ServiceRequest.RequestStatus> ACTIVE_STATUSES = List.of(
            ServiceRequest.RequestStatus.PENDING,
            ServiceRequest.RequestStatus.ACCEPTED,
            ServiceRequest.RequestStatus.IN_PROGRESS
    );

    @Override
    @EntityGraph(attributePaths = {"service", "service.provider", "client"})
    Page<ServiceRequest> findAll(Specification<ServiceRequest> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"service", "service.provider", "client"})
    Optional<ServiceRequest> findById(Long id);

    boolean existsByServiceIdAndStatusIn(Long serviceId, Collection<ServiceRequest.RequestStatus> statuses);

    @Query("""
            SELECT COUNT(sr) > 0 FROM ServiceRequest sr
            WHERE (sr.client.id = :userId OR sr.service.provider.id = :userId)
              AND sr.status IN :statuses
            """)
    boolean existsActiveRequestsForUser(@Param("userId") Long userId,
                                        @Param("statuses") Collection<ServiceRequest.RequestStatus> statuses);
}
