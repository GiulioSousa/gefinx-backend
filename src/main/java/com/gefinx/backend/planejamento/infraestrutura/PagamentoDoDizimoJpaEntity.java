package com.gefinx.backend.planejamento.infraestrutura;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "pagamentos_do_dizimo")
public class PagamentoDoDizimoJpaEntity {

    @Id
    @Column(name = "transacao_id")
    private Long transacaoId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    /** O primeiro dia do mês a que a fração pertence. */
    @Column(name = "mes", nullable = false)
    private LocalDate mes;

    protected PagamentoDoDizimoJpaEntity() {
    }

    public PagamentoDoDizimoJpaEntity(Long transacaoId, Long usuarioId, LocalDate mes) {
        this.transacaoId = transacaoId;
        this.usuarioId = usuarioId;
        this.mes = mes;
    }

    public Long getTransacaoId() {
        return transacaoId;
    }

    public LocalDate getMes() {
        return mes;
    }
}
