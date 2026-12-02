package com.servicehub.servicehubapi.dto.review;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Dados para avaliação de uma ordem de serviço concluída")
public class CreateReviewDTO {

    @Schema(description = "Nota de 1 a 5", example = "5", minimum = "1", maximum = "5")
    @NotNull(message = "A nota é obrigatória.")
    @Min(value = 1, message = "A nota mínima é 1.")
    @Max(value = 5, message = "A nota máxima é 5.")
    private Integer rating;

    @Schema(description = "Comentário sobre o atendimento", example = "Pontual e caprichosa.", maxLength = 1000)
    @Size(max = 1000, message = "O comentário deve ter no máximo 1000 caracteres.")
    private String comment;
}
