package com.servicehub.servicehubapi.model;

import com.servicehub.servicehubapi.util.TimeUtils;
import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Data
@Table(name = "services")
public class Service_ {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ServiceCategory category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_id", nullable = false)
    private User provider;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = TimeUtils.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = TimeUtils.now();
    }

    public enum ServiceCategory {
        ELETRICA,
        HIDRAULICA,
        LIMPEZA,
        JARDINAGEM,
        PINTURA,
        MARCENARIA,
        REFORMAS,
        MANUTENCAO,
        CLIMATIZACAO,
        CHAVEIRO,
        DEDETIZACAO,
        TI_SUPORTE,
        DESIGN,
        MARKETING,
        FOTOGRAFIA,
        AULAS,
        SAUDE,
        ESTETICA,
        TRANSPORTE,
        EVENTOS,
        OUTROS
    }
}


