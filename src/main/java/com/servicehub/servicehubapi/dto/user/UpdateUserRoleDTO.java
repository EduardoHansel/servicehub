package com.servicehub.servicehubapi.dto.user;

import com.servicehub.servicehubapi.model.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Dados para alteração do papel de um usuário (somente ADMIN)")
public class UpdateUserRoleDTO {

    @Schema(description = "Novo papel do usuário", example = "PROVIDER")
    @NotNull(message = "O perfil é obrigatório")
    private Role role;
}
