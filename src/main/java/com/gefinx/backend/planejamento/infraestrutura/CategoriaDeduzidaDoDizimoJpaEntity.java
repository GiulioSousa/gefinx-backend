package com.gefinx.backend.planejamento.infraestrutura;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categorias_deduzidas_do_dizimo")
public class CategoriaDeduzidaDoDizimoJpaEntity {

    @Id
    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    protected CategoriaDeduzidaDoDizimoJpaEntity() {
    }

    public CategoriaDeduzidaDoDizimoJpaEntity(Long categoriaId, Long usuarioId) {
        this.categoriaId = categoriaId;
        this.usuarioId = usuarioId;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }
}
