package com.servicehub.servicehubapi.dto.info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Informações básicas de status e versão da API")
public record InfoResponseDTO(
        @Schema(description = "Estado operacional da API", example = "OK")
        String status,

        @Schema(description = "Versão da API", example = "1.0.0")
        String version,

        @Schema(description = "Mensagem descritiva", example = "ServiceHub API em operação")
        String message
) {
}
