package com.servicehub.servicehubapi.dto.user;

import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.validation.AllowedRoles;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Dados para cadastro de um novo usuário")
public class CreateUserDTO {

    @Schema(description = "Nome completo do usuário", example = "Maria Silva", minLength = 2, maxLength = 100)
    @NotBlank(message = "O nome completo é obrigatório")
    @Size(min = 2, max = 100, message = "O nome completo deve ter entre 2 e 100 caracteres")
    private String fullName;

    @Schema(description = "Email do usuário", example = "maria.silva@email.com")
    @NotBlank(message = "O email é obrigatório")
    @Email(message = "Formato de email inválido")
    @Size(max = 255, message = "O email deve ter no máximo 255 caracteres")
    private String email;

    @Schema(description = "Senha de acesso (8 a 72 caracteres, com ao menos uma letra maiúscula e um número)",
            example = "Senha123", minLength = 8, maxLength = 72)
    @NotBlank(message = "A senha é obrigatória")
    @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
    @Pattern(regexp = "^(?=.*[A-Z])(?=.*\\d).+$",
            message = "A senha deve conter ao menos uma letra maiúscula e um número")
    private String password;

    @Schema(description = "Telefone para contato", example = "62999990000", maxLength = 20)
    @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres")
    private String phone;

    @Schema(description = "Biografia curta do usuário", example = "Eletricista há 12 anos", maxLength = 2000)
    @Size(max = 2000, message = "A biografia deve ter no máximo 2000 caracteres")
    private String bio;

    @Schema(description = "URL da foto de perfil", example = "https://example.com/avatar.jpg", maxLength = 500)
    @Size(max = 500, message = "A URL do avatar deve ter no máximo 500 caracteres")
    private String avatarUrl;

    @Schema(description = "Perfil do usuário no cadastro (CLIENT ou PROVIDER). ADMIN não é permitido.",
            example = "PROVIDER", allowableValues = {"CLIENT", "PROVIDER"})
    @NotNull(message = "O perfil é obrigatório")
    @AllowedRoles(value = {Role.CLIENT, Role.PROVIDER}, message = "Perfil permitido no cadastro: CLIENT ou PROVIDER")
    private Role role;

    public void setEmail(String email) {
        this.email = email == null ? null : email.strip();
    }
}
