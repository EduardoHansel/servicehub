package com.servicehub.servicehubapi.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Dados para atualização do perfil de um usuário existente")
public class UpdateUserDTO {

    @Schema(description = "Nome completo atualizado", example = "Maria Silva", minLength = 2, maxLength = 100)
    @NotBlank(message = "O nome completo é obrigatório")
    @Size(min = 2, max = 100, message = "O nome completo deve ter entre 2 e 100 caracteres")
    private String fullName;

    @Schema(description = "Telefone para contato", example = "62999990000", maxLength = 20)
    @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres")
    private String phone;

    @Schema(description = "Biografia curta do usuário", example = "Eletricista há 12 anos", maxLength = 2000)
    @Size(max = 2000, message = "A biografia deve ter no máximo 2000 caracteres")
    private String bio;

    @Schema(description = "URL da foto de perfil", example = "https://example.com/avatar.jpg", maxLength = 500)
    @Size(max = 500, message = "A URL do avatar deve ter no máximo 500 caracteres")
    private String avatarUrl;
}
