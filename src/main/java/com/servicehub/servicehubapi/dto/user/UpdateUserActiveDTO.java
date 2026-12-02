package com.servicehub.servicehubapi.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Dados para ativação ou desativação de um usuário (somente ADMIN)")
public class UpdateUserActiveDTO {

    @Schema(description = "Indica se o usuário deve ficar ativo ou inativo", example = "false")
    @NotNull(message = "O status ativo é obrigatório")
    private Boolean active;
}
