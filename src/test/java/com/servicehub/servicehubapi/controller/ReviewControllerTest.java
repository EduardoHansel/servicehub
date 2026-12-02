package com.servicehub.servicehubapi.controller;

import com.servicehub.servicehubapi.dto.review.ResponseReviewDTO;
import com.servicehub.servicehubapi.exception.ResourceNotFoundException;
import com.servicehub.servicehubapi.security.JwtService;
import com.servicehub.servicehubapi.service.ReviewService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReviewController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Testes da Camada Web - ReviewController")
class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReviewService reviewService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @DisplayName("GET /api/v1/reviews/{id} - Deve retornar avaliação pública")
    void findById_Success() throws Exception {
        ResponseReviewDTO dto = new ResponseReviewDTO(4L, 31L, 12L, 9L, "João", (short) 5, "Ótimo", LocalDateTime.now());
        when(reviewService.findById(4L)).thenReturn(dto);

        mockMvc.perform(get("/api/v1/reviews/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.rating").value(5));
    }

    @Test
    @DisplayName("GET /api/v1/reviews/{id} - Deve retornar 404 ProblemDetail quando não existir")
    void findById_NotFound() throws Exception {
        when(reviewService.findById(999L)).thenThrow(new ResourceNotFoundException("Avaliação não encontrada: 999"));

        mockMvc.perform(get("/api/v1/reviews/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
