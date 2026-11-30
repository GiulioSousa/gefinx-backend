package com.gefinx.backend.planejamento.infraestrutura;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "dizimo")
public class DizimoJpaEntity {

    @Id
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "inicio", nullable = false)
    private LocalDate inicio;

    protected DizimoJpaEntity() {
    }

    public DizimoJpaEntity(Long usuarioId, LocalDate inicio) {
        this.usuarioId = usuarioId;
        this.inicio = inicio;
    }

    public LocalDate getInicio() {
        return inicio;
    }
}
