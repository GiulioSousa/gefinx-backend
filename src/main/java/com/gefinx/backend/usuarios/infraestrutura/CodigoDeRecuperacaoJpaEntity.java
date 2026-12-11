package com.gefinx.backend.usuarios.infraestrutura;

import com.gefinx.backend.usuarios.dominio.CodigoDeRecuperacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Os instantes vão para {@code TIMESTAMP} na zona do sistema, como em {@link TokenDeRenovacaoJpaEntity}. */
@Entity
@Table(name = "codigos_de_recuperacao")
public class CodigoDeRecuperacaoJpaEntity {

    @Id
    @Column(length = 64)
    private String hash;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "gerado_em", nullable = false)
    private LocalDateTime geradoEm;

    @Column(name = "usado_em")
    private LocalDateTime usadoEm;

    protected CodigoDeRecuperacaoJpaEntity() {
    }

    static CodigoDeRecuperacaoJpaEntity deDominio(CodigoDeRecuperacao codigo) {
        var entidade = new CodigoDeRecuperacaoJpaEntity();
        entidade.hash = codigo.hash();
        entidade.usuarioId = codigo.usuarioId();
        entidade.geradoEm = paraBanco(codigo.geradoEm());
        entidade.usadoEm = codigo.usadoEm() == null ? null : paraBanco(codigo.usadoEm());
        return entidade;
    }

    CodigoDeRecuperacao paraDominio() {
        return new CodigoDeRecuperacao(hash, usuarioId, doBanco(geradoEm), usadoEm == null ? null : doBanco(usadoEm));
    }

    static LocalDateTime paraBanco(Instant instante) {
        return LocalDateTime.ofInstant(instante, ZoneId.systemDefault());
    }

    private static Instant doBanco(LocalDateTime instante) {
        return instante.atZone(ZoneId.systemDefault()).toInstant();
    }
}
