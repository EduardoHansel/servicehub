package com.servicehub.servicehubapi.dto.service;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.servicehub.servicehubapi.model.Service_;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Representa os dados de um serviço retornados pela API")
public class ResponseServiceDTO {
    @Schema(description = "ID do serviço", example = "12")
    private Long id;

    @Schema(description = "Título do serviço", example = "Instalação elétrica residencial")
    private String title;

    @Schema(description = "Descrição do serviço", example = "Tomadas, disjuntores e fiação")
    private String description;

    @Schema(description = "Preço do serviço", example = "150.00")
    private BigDecimal price;

    @Schema(description = "Categoria", example = "ELETRICA")
    private Service_.ServiceCategory category;

    @Schema(description = "Status do serviço", example = "true")
    private Boolean active;

    @Schema(description = "ID do prestador proprietário", example = "7")
    private Long providerId;

    @Schema(description = "Nome do prestador proprietário", example = "Maria Silva")
    private String providerName;

    @Schema(description = "Data e hora de criação (Brasília)", example = "2026-11-05T14:35:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @Schema(description = "Data e hora da última atualização (Brasília)", example = "2026-11-05T14:35:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    public ResponseServiceDTO(Service_ service) {
        this.id = service.getId();
        this.title = service.getTitle();
        this.description = service.getDescription();
        this.price = service.getPrice();
        this.category = service.getCategory();
        this.active = service.getActive();
        this.providerId = service.getProvider() != null ? service.getProvider().getId() : null;
        this.providerName = service.getProvider() != null ? service.getProvider().getFullName() : null;
        this.createdAt = service.getCreatedAt();
        this.updatedAt = service.getUpdatedAt();
    }
}
