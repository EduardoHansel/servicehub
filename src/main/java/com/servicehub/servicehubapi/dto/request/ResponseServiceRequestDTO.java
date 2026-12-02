package com.servicehub.servicehubapi.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.servicehub.servicehubapi.model.ServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Representa os dados de uma ordem de serviço retornados pela API")
public class ResponseServiceRequestDTO {

    @Schema(description = "ID da ordem de serviço", example = "31")
    private Long id;

    @Schema(description = "ID do serviço contratado", example = "12")
    private Long serviceId;

    @Schema(description = "Título do serviço contratado", example = "Instalação elétrica residencial")
    private String serviceTitle;

    @Schema(description = "ID do cliente que abriu a ordem", example = "9")
    private Long clientId;

    @Schema(description = "Nome do cliente que abriu a ordem", example = "João Pereira")
    private String clientName;

    @Schema(description = "ID do prestador dono do serviço", example = "7")
    private Long providerId;

    @Schema(description = "Status atual da ordem", example = "PENDING")
    private ServiceRequest.RequestStatus status;

    @Schema(description = "Preço congelado no momento da contratação", example = "150.00")
    private BigDecimal totalPrice;

    @Schema(description = "Data e hora agendada", example = "2026-11-10T09:00:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime scheduledAt;

    @Schema(description = "Observações da ordem", example = "Apartamento 302, interfone 3021")
    private String notes;

    @Schema(description = "Data e hora de criação (Brasília)", example = "2026-11-05T15:00:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @Schema(description = "Data e hora da última atualização (Brasília)", example = "2026-11-05T15:00:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    public ResponseServiceRequestDTO(ServiceRequest request) {
        this.id = request.getId();
        this.serviceId = request.getService() != null ? request.getService().getId() : null;
        this.serviceTitle = request.getService() != null ? request.getService().getTitle() : null;
        this.clientId = request.getClient() != null ? request.getClient().getId() : null;
        this.clientName = request.getClient() != null ? request.getClient().getFullName() : null;
        this.providerId = request.getService() != null && request.getService().getProvider() != null
                ? request.getService().getProvider().getId()
                : null;
        this.status = request.getStatus();
        this.totalPrice = request.getTotalPrice();
        this.scheduledAt = request.getScheduledAt();
        this.notes = request.getNotes();
        this.createdAt = request.getCreatedAt();
        this.updatedAt = request.getUpdatedAt();
    }
}
