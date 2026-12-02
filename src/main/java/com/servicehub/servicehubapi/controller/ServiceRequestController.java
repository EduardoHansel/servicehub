package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.request.CreateServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.ResponseServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.UpdateServiceRequestStatusDTO;
import com.servicehub.servicehubapi.dto.review.CreateReviewDTO;
import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.security.UserPrincipal;
import com.servicehub.servicehubapi.service.ReviewService;
import com.servicehub.servicehubapi.service.ServiceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/service-requests")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Ordens de Serviço", description = "Contratação de serviços, ciclo de vida e avaliações.")
public class ServiceRequestController {

    private final ServiceRequestService serviceRequestService;
    private final ReviewService reviewService;

    public ServiceRequestController(ServiceRequestService serviceRequestService, ReviewService reviewService) {
        this.serviceRequestService = serviceRequestService;
        this.reviewService = reviewService;
    }

    @PostMapping
    @Operation(summary = "Abre uma ordem de serviço",
            description = "Contrata um serviço ativo com status inicial PENDING (CLIENT ou PROVIDER; ADMIN recebe 403).")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Ordem criada com sucesso",
                    content = @Content(schema = @Schema(implementation = ResponseServiceRequestDTO.class))),
            @ApiResponse(responseCode = "400", description = "Dados inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Acesso proibido para ADMIN",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Serviço não encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Serviço inativo ou do próprio usuário",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ResponseServiceRequestDTO> create(
            @RequestBody @Valid CreateServiceRequestDTO dto,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        ResponseServiceRequestDTO created = serviceRequestService.create(dto, actor);
        return ResponseEntity.created(URI.create("/api/v1/service-requests/" + created.getId())).body(created);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Lista ordens de serviço (Paginado)",
            description = "Lista as ordens em que o usuário é cliente ou prestador (ADMIN vê todas).")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Página de ordens retornada com sucesso"),
            @ApiResponse(responseCode = "400", description = "Parâmetros de filtro inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public Page<ResponseServiceRequestDTO> findAll(
            @Parameter(description = "Filtrar por status") @RequestParam(required = false) ServiceRequest.RequestStatus status,
            @Parameter(description = "Filtrar por participação: client ou provider") @RequestParam(required = false) String role,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return serviceRequestService.findAll(status, role, actor, pageable);
    }

    @GetMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Busca ordem por ID",
            description = "Retorna uma ordem para o cliente, prestador do serviço ou ADMIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Ordem encontrada",
                    content = @Content(schema = @Schema(implementation = ResponseServiceRequestDTO.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Acesso negado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ordem não encontrada",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseServiceRequestDTO findById(
            @PathVariable Long id,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        return serviceRequestService.findById(id, actor);
    }

    @PatchMapping("/{id}/status")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Altera status da ordem",
            description = "Executa transição válida da máquina de estados conforme papel do ator.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Status atualizado com sucesso",
                    content = @Content(schema = @Schema(implementation = ResponseServiceRequestDTO.class))),
            @ApiResponse(responseCode = "400", description = "Dados inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Sem permissão para esta ordem ou transição",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ordem não encontrada",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Transição de status inválida",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseServiceRequestDTO updateStatus(
            @PathVariable Long id,
            @RequestBody @Valid UpdateServiceRequestStatusDTO dto,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        return serviceRequestService.updateStatus(id, dto.getStatus(), actor);
    }

    @PostMapping("/{id}/reviews")
    @Operation(summary = "Avalia uma ordem concluída",
            description = "Permite que o cliente da ordem registre uma avaliação única após COMPLETED.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Avaliação registrada com sucesso",
                    content = @Content(schema = @Schema(implementation = ResponseReviewDTO.class))),
            @ApiResponse(responseCode = "400", description = "Dados inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Apenas o cliente da ordem pode avaliar",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ordem não encontrada",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Ordem não concluída ou já avaliada",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ResponseReviewDTO> createReview(
            @PathVariable Long id,
            @RequestBody @Valid CreateReviewDTO dto,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        ResponseReviewDTO created = reviewService.create(id, dto, actor);
        return ResponseEntity.created(URI.create("/api/v1/reviews/" + created.getId())).body(created);
    }
}
