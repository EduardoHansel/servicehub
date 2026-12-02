package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.dto.service.CreateServiceDTO;
import com.servicehub.servicehubapi.dto.service.ResponseServiceDTO;
import com.servicehub.servicehubapi.dto.service.UpdateServiceDTO;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.security.UserPrincipal;
import com.servicehub.servicehubapi.service.ReviewService;
import com.servicehub.servicehubapi.service.ServiceService;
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

import java.math.BigDecimal;
import java.net.URI;

@RestController
@RequestMapping("/api/v1/services")
@Tag(name = "Serviços", description = "Operações de catálogo e gerenciamento de serviços da plataforma ServiceHub.")
public class ServiceController {

    private final ServiceService serviceService;
    private final ReviewService reviewService;

    public ServiceController(ServiceService serviceService, ReviewService reviewService) {
        this.serviceService = serviceService;
        this.reviewService = reviewService;
    }

    @PostMapping
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "Cria um novo serviço",
            description = "Cadastra um novo serviço vinculado ao prestador autenticado (somente PROVIDER).",
            operationId = "createService"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Serviço criado com sucesso.",
                    content = @Content(schema = @Schema(implementation = ResponseServiceDTO.class))),
            @ApiResponse(responseCode = "400", description = "Dados da requisição inválidos.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Acesso proibido.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<ResponseServiceDTO> create(
            @Parameter(description = "Dados para criação do serviço", required = true)
            @RequestBody @Valid CreateServiceDTO dto,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        ResponseServiceDTO created = serviceService.createService(dto, actor);
        return ResponseEntity.created(URI.create("/api/v1/services/" + created.getId())).body(created);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Lista serviços ativos (Paginado)",
            description = "Catálogo público paginado de serviços ativos com filtros opcionais.")
    @ApiResponse(responseCode = "200", description = "Página de serviços retornada com sucesso.")
    public Page<ResponseServiceDTO> findAll(
            @Parameter(description = "Filtro por categoria") @RequestParam(required = false) Service_.ServiceCategory category,
            @Parameter(description = "Filtro por ID do prestador") @RequestParam(required = false) Long providerId,
            @Parameter(description = "Preço mínimo") @RequestParam(required = false) BigDecimal minPrice,
            @Parameter(description = "Preço máximo") @RequestParam(required = false) BigDecimal maxPrice,
            @Parameter(description = "Busca por título (case-insensitive)") @RequestParam(required = false) String q,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return serviceService.findAll(category, providerId, minPrice, maxPrice, q, pageable);
    }

    @GetMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Busca serviço por ID",
            description = "Retorna os detalhes de um serviço. Serviços inativos ficam visíveis apenas ao dono ou ADMIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Serviço encontrado com sucesso.",
                    content = @Content(schema = @Schema(implementation = ResponseServiceDTO.class))),
            @ApiResponse(responseCode = "404", description = "Serviço não encontrado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseServiceDTO findById(
            @Parameter(description = "ID do serviço a ser buscado", required = true)
            @PathVariable long id,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        return serviceService.findById(id, actor);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Atualiza serviço",
            description = "Atualiza os dados de um serviço existente. Permitido ao provedor proprietário ou ADMIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Serviço atualizado com sucesso.",
                    content = @Content(schema = @Schema(implementation = ResponseServiceDTO.class))),
            @ApiResponse(responseCode = "400", description = "Dados inválidos.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Acesso negado para modificar serviço de outro usuário.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Serviço não encontrado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Não é possível desativar serviço com ordens ativas.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseServiceDTO updateService(
            @Parameter(description = "ID do serviço a ser atualizado", required = true)
            @PathVariable long id,
            @Parameter(description = "Novos dados do serviço", required = true)
            @RequestBody @Valid UpdateServiceDTO dto,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        return serviceService.updateService(id, dto, actor);
    }

    @DeleteMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Desativa serviço (exclusão lógica)",
            description = "Marca o serviço como inativo. Permitido ao provedor proprietário ou ADMIN.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Serviço desativado com sucesso."),
            @ApiResponse(responseCode = "401", description = "Não autenticado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Acesso negado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Serviço não encontrado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Serviço possui ordens ativas.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> deleteService(
            @Parameter(description = "ID do serviço a ser desativado", required = true)
            @PathVariable long id,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        serviceService.deleteService(id, actor);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/reviews")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Lista avaliações do serviço (Paginado)",
            description = "Retorna uma página com as avaliações públicas de um serviço.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Página de avaliações retornada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Serviço não encontrado.",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public Page<ResponseReviewDTO> findReviews(
            @Parameter(description = "ID do serviço", required = true) @PathVariable long id,
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return reviewService.findByServiceId(id, actor, pageable);
    }
}
