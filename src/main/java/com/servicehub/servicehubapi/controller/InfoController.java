package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.info.InfoResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/info")
@Tag(name = "Operação", description = "Informações de status e versão da API.")
public class InfoController {

    private final String version;

    public InfoController(@Value("${info.app.version:1.0.0}") String version) {
        this.version = version;
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Informações da API", description = "Endpoint público que retorna status, versão e mensagem da API.")
    @ApiResponse(responseCode = "200", description = "API disponível")
    public InfoResponseDTO info() {
        return new InfoResponseDTO("UP", version, "ServiceHub API em operação");
    }
}
