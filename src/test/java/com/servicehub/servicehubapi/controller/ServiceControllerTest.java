package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.dto.service.CreateServiceDTO;
import com.servicehub.servicehubapi.dto.service.ResponseServiceDTO;
import com.servicehub.servicehubapi.dto.service.UpdateServiceDTO;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.model.Role;
import com.servicehub.servicehubapi.model.Service_;
import com.servicehub.servicehubapi.model.User;
import com.servicehub.servicehubapi.security.JwtService;
import com.servicehub.servicehubapi.service.ReviewService;
import com.servicehub.servicehubapi.service.ServiceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ServiceController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Testes da Camada Web - ServiceController")
class ServiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ServiceService serviceService;

    @MockitoBean
    private ReviewService reviewService;

    @MockitoBean
    private JwtService jwtService;

    private ResponseServiceDTO sampleResponse;

    @BeforeEach
    void setUp() {
        User provider = new User();
        provider.setId(10L);
        provider.setFullName("Provedor Teste");
        provider.setEmail("provedor@test.com");
        provider.setRole(Role.PROVIDER);

        Service_ s = new Service_();
        s.setId(100L);
        s.setTitle("Chaveiro 24h");
        s.setDescription("Abertura de portas");
        s.setPrice(new BigDecimal("150.00"));
        s.setCategory(Service_.ServiceCategory.CHAVEIRO);
        s.setProvider(provider);
        s.setActive(true);

        sampleResponse = new ResponseServiceDTO(s);
    }

    @Test
    @DisplayName("GET /api/v1/services - Deve retornar página de serviços com filtros")
    void findAll_Returns200() throws Exception {
        when(serviceService.findAll(any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sampleResponse)));

        mockMvc.perform(get("/api/v1/services?page=0&size=20&category=CHAVEIRO&q=chaveiro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(100))
                .andExpect(jsonPath("$.content[0].title").value("Chaveiro 24h"))
                .andExpect(jsonPath("$.content[0].providerId").value(10));
    }

    @Test
    @DisplayName("GET /api/v1/services/{id} - Deve retornar serviço por ID")
    void findById_Success() throws Exception {
        when(serviceService.findById(eq(100L), any())).thenReturn(sampleResponse);

        mockMvc.perform(get("/api/v1/services/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100));
    }

    @Test
    @DisplayName("GET /api/v1/services/{id} - Deve retornar 404 ProblemDetail para serviço inexistente")
    void findById_NotFound() throws Exception {
        when(serviceService.findById(eq(999L), any()))
                .thenThrow(new ResourceNotFoundException("Serviço não encontrado: 999"));

        mockMvc.perform(get("/api/v1/services/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/v1/services - Deve criar serviço e retornar 201 com Location")
    void createService_Success() throws Exception {
        CreateServiceDTO dto = new CreateServiceDTO();
        dto.setTitle("Chaveiro 24h");
        dto.setDescription("Abertura de portas");
        dto.setPrice(new BigDecimal("150.00"));
        dto.setCategory(Service_.ServiceCategory.CHAVEIRO);

        when(serviceService.createService(any(CreateServiceDTO.class), any())).thenReturn(sampleResponse);

        mockMvc.perform(post("/api/v1/services")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/services/100"))
                .andExpect(jsonPath("$.id").value(100));
    }

    @Test
    @DisplayName("POST /api/v1/services - Deve retornar 400 ProblemDetail quando campos obrigatórios estiverem ausentes")
    void createService_Invalid_Returns400() throws Exception {
        CreateServiceDTO dto = new CreateServiceDTO();

        mockMvc.perform(post("/api/v1/services")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("POST /api/v1/services - Deve retornar 400 listando valores aceitos quando enum for desconhecido")
    void createService_UnknownEnum_ListsAcceptedValues() throws Exception {
        String json = """
                {
                  "title": "Teste",
                  "price": 100.00,
                  "category": "CATEGORIA_INEXISTENTE"
                }
                """;

        mockMvc.perform(post("/api/v1/services")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("ELETRICA")));
    }

    @Test
    @DisplayName("PUT /api/v1/services/{id} - Deve atualizar serviço")
    void updateService_Success() throws Exception {
        UpdateServiceDTO dto = new UpdateServiceDTO();
        dto.setTitle("Chaveiro Atualizado");
        dto.setDescription("Nova descrição");
        dto.setPrice(new BigDecimal("200.00"));
        dto.setCategory(Service_.ServiceCategory.MANUTENCAO);
        dto.setActive(true);

        when(serviceService.updateService(eq(100L), any(UpdateServiceDTO.class), any())).thenReturn(sampleResponse);

        mockMvc.perform(put("/api/v1/services/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/services/{id} - Deve desativar serviço e retornar 204")
    void deleteService_Success() throws Exception {
        doNothing().when(serviceService).deleteService(eq(100L), any());

        mockMvc.perform(delete("/api/v1/services/100"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("GET /api/v1/services/{id}/reviews - Deve retornar página de avaliações")
    void findReviews_Success() throws Exception {
        ResponseReviewDTO review = new ResponseReviewDTO(4L, 31L, 100L, 9L, "João", (short) 5, "Ótimo", null);
        when(reviewService.findByServiceId(eq(100L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(review)));

        mockMvc.perform(get("/api/v1/services/100/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(4))
                .andExpect(jsonPath("$.content[0].rating").value(5));
    }
}
