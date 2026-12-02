package com.servicehub.servicehubapi.dto.user;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.User;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Representa os dados de um usuário retornados pela API")
public class ResponseUserDTO {
    @Schema(description = "ID do usuário", example = "7")
    private Long id;

    @Schema(description = "Nome completo do usuário", example = "Maria Silva")
    private String fullName;

    @Schema(description = "Email do usuário", example = "maria.silva@email.com")
    private String email;

    @Schema(description = "Perfil de acesso do usuário", example = "PROVIDER")
    private Role role;

    @Schema(description = "Telefone de contato", example = "62999990000")
    private String phone;

    @Schema(description = "Biografia curta", example = "Eletricista há 12 anos")
    private String bio;

    @Schema(description = "URL da foto de perfil", example = "https://example.com/avatar.jpg")
    private String avatarUrl;

    @Schema(description = "Status indicando se o usuário está ativo", example = "true")
    private Boolean active;

    @Schema(description = "Data e hora de criação (Brasília)", example = "2026-11-05T14:30:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @Schema(description = "Data e hora da última atualização (Brasília)", example = "2026-11-05T14:30:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    public ResponseUserDTO(User user) {
        this.id = user.getId();
        this.fullName = user.getFullName();
        this.email = user.getEmail();
        this.role = user.getRole();
        this.phone = user.getPhone();
        this.bio = user.getBio();
        this.avatarUrl = user.getAvatarUrl();
        this.active = user.getActive();
        this.createdAt = user.getCreatedAt();
        this.updatedAt = user.getUpdatedAt();
    }
}
