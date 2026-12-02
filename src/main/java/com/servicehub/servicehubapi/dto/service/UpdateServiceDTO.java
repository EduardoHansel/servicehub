package com.servicehub.servicehubapi.dto.service;

import com.servicehub.servicehubapi.model.Service_;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "Dados para atualização de um serviço")
public class UpdateServiceDTO {

    @Schema(description = "Título do serviço", example = "Instalação elétrica residencial", minLength = 3, maxLength = 150)
    @NotBlank(message = "O título é obrigatório.")
    @Size(min = 3, max = 150, message = "O título deve ter entre 3 e 150 caracteres.")
    private String title;

    @Schema(description = "Descrição atualizada do serviço", example = "Tomadas, disjuntores e fiação", maxLength = 2000)
    @Size(max = 2000, message = "A descrição deve ter no máximo 2000 caracteres.")
    private String description;

    @Schema(description = "Preço atualizado do serviço", example = "160.00")
    @NotNull(message = "O preço deve ser informado.")
    @DecimalMin(value = "0.01", message = "O preço deve ser de pelo menos 0.01.")
    @DecimalMax(value = "99999999.99", message = "O preço deve ser no máximo 99999999.99.")
    @Digits(integer = 8, fraction = 2, message = "O preço deve ter até 8 dígitos inteiros e 2 decimais.")
    private BigDecimal price;

    @Schema(description = "Nova categoria do serviço", example = "ELETRICA")
    @NotNull(message = "A categoria deve ser informada.")
    private Service_.ServiceCategory category;

    @Schema(description = "Indica se o serviço está ativo ou não", example = "true")
    private Boolean active;
}
