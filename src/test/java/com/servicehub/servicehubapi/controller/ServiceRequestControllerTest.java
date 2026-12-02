package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.request.CreateServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.ResponseServiceRequestDTO;
import com.servicehub.servicehubapi.dto.request.UpdateServiceRequestStatusDTO;
import com.servicehub.servicehubapi.dto.review.CreateReviewDTO;
import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.exception.InvalidStatusTransitionException;
import com.servicehub.servicehubapi.model.ServiceRequest;
import com.servicehub.servicehubapi.security.JwtService;
import com.servicehub.servicehubapi.service.ReviewService;
import com.servicehub.servicehubapi.service.ServiceRequestService;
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
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ServiceRequestController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Testes da Camada Web - ServiceRequestController")
class ServiceRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ServiceRequestService serviceRequestService;

    @MockitoBean
    private ReviewService reviewService;

    @MockitoBean
    private JwtService jwtService;

    private ResponseServiceRequestDTO sampleOrder;

    @BeforeEach
    void setUp() {
        sampleOrder = new ResponseServiceRequestDTO(
                31L, 12L, "Instalação elétrica", 9L, "João", 7L,
                ServiceRequest.RequestStatus.PENDING, new BigDecimal("150.00"),
                LocalDateTime.now().plusDays(2), "Notas", LocalDateTime.now(), LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("POST /api/v1/service-requests - Deve criar ordem com 201 e header Location")
    void create_Success() throws Exception {
        CreateServiceRequestDTO dto = new CreateServiceRequestDTO();
        dto.setServiceId(12L);
        dto.setScheduledAt(LocalDateTime.now().plusDays(2));
        dto.setNotes("Notas");

        when(serviceRequestService.create(any(CreateServiceRequestDTO.class), any())).thenReturn(sampleOrder);

        mockMvc.perform(post("/api/v1/service-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/service-requests/31"))
                .andExpect(jsonPath("$.id").value(31))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("GET /api/v1/service-requests - Deve retornar página de ordens")
    void findAll_Success() throws Exception {
        when(serviceRequestService.findAll(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sampleOrder)));

        mockMvc.perform(get("/api/v1/service-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(31));
    }

    @Test
    @DisplayName("GET /api/v1/service-requests/{id} - Deve retornar ordem por ID")
    void findById_Success() throws Exception {
        when(serviceRequestService.findById(eq(31L), any())).thenReturn(sampleOrder);

        mockMvc.perform(get("/api/v1/service-requests/31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(31));
    }

    @Test
    @DisplayName("PATCH /api/v1/service-requests/{id}/status - Deve retornar 409 ProblemDetail em transição inválida")
    void updateStatus_InvalidTransition_Returns409() throws Exception {
        UpdateServiceRequestStatusDTO dto = new UpdateServiceRequestStatusDTO();
        dto.setStatus(ServiceRequest.RequestStatus.PENDING);

        when(serviceRequestService.updateStatus(eq(31L), eq(ServiceRequest.RequestStatus.PENDING), any()))
                .thenThrow(new InvalidStatusTransitionException("Não é possível mudar de COMPLETED para PENDING."));

        mockMvc.perform(patch("/api/v1/service-requests/31/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:servicehub:problem:invalid-transition"));
    }

    @Test
    @DisplayName("POST /api/v1/service-requests/{id}/reviews - Deve criar avaliação com 201 e Location")
    void createReview_Success() throws Exception {
        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setRating(5);
        dto.setComment("Muito bom");

        ResponseReviewDTO review = new ResponseReviewDTO(4L, 31L, 12L, 9L, "João", (short) 5, "Muito bom", LocalDateTime.now());
        when(reviewService.create(eq(31L), any(CreateReviewDTO.class), any())).thenReturn(review);

        mockMvc.perform(post("/api/v1/service-requests/31/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/reviews/4"))
                .andExpect(jsonPath("$.id").value(4));
    }
}
