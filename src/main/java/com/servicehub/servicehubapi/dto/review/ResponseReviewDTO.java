package com.servicehub.servicehubapi.dto.review;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.servicehub.servicehubapi.model.Review;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Representa os dados de uma avaliação retornados pela API")
public class ResponseReviewDTO {

    @Schema(description = "ID da avaliação", example = "4")
    private Long id;

    @Schema(description = "ID da ordem de serviço avaliada", example = "31")
    private Long requestId;

    @Schema(description = "ID do serviço avaliado", example = "12")
    private Long serviceId;

    @Schema(description = "ID do avaliador (cliente)", example = "9")
    private Long reviewerId;

    @Schema(description = "Nome do avaliador", example = "João Pereira")
    private String reviewerName;

    @Schema(description = "Nota atribuída (1 a 5)", example = "5")
    private Short rating;

    @Schema(description = "Comentário da avaliação", example = "Pontual e caprichosa.")
    private String comment;

    @Schema(description = "Data e hora de criação (Brasília)", example = "2026-11-10T12:10:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    public ResponseReviewDTO(Review review) {
        this.id = review.getId();
        this.requestId = review.getServiceRequest() != null ? review.getServiceRequest().getId() : null;
        this.serviceId = review.getServiceRequest() != null && review.getServiceRequest().getService() != null
                ? review.getServiceRequest().getService().getId()
                : null;
        this.reviewerId = review.getReviewer() != null ? review.getReviewer().getId() : null;
        this.reviewerName = review.getReviewer() != null ? review.getReviewer().getFullName() : null;
        this.rating = review.getRating();
        this.comment = review.getComment();
        this.createdAt = review.getCreatedAt();
    }
}
