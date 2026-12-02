package com.servicehub.servicehubapi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "Dados para abertura de uma nova ordem de serviço")
public class CreateServiceRequestDTO {

    @Schema(description = "ID do serviço contratado", example = "12")
    @NotNull(message = "O ID do serviço é obrigatório.")
    @Positive(message = "O ID do serviço deve ser positivo.")
    private Long serviceId;

    @Schema(description = "Data e hora prevista para execução (no futuro)", example = "2027-11-10T09:00:00")
    @Future(message = "A data de agendamento deve estar no futuro.")
    private LocalDateTime scheduledAt;

    @Schema(description = "Observações adicionais do cliente", example = "Apartamento 302, interfone 3021", maxLength = 1000)
    @Size(max = 1000, message = "As observações devem ter no máximo 1000 caracteres.")
    private String notes;
}
