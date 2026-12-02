package com.servicehub.servicehubapi.dto.request;

import com.servicehub.servicehubapi.model.ServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Dados para transição de status de uma ordem de serviço")
public class UpdateServiceRequestStatusDTO {

    @Schema(description = "Novo status desejado", example = "ACCEPTED")
    @NotNull(message = "O status é obrigatório.")
    private ServiceRequest.RequestStatus status;
}
