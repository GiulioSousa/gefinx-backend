package com.gefinx.backend.usuarios.infraestrutura;

import com.gefinx.backend.usuarios.dominio.TokenDeRenovacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Os instantes vão para {@code TIMESTAMP} na zona do sistema, como a marca de revogação de
 * {@code usuarios}: as duas são comparadas entre si na renovação, e precisam estar no mesmo pé.
 */
@Entity
@Table(name = "tokens_de_renovacao")
public class TokenDeRenovacaoJpaEntity {

    @Id
    @Column(length = 64)
    private String hash;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false)
    private UUID sessao;

    @Column(name = "sessao_iniciada_em", nullable = false)
    private LocalDateTime sessaoIniciadaEm;

    @Column(name = "emitido_em", nullable = false)
    private LocalDateTime emitidoEm;

    @Column(name = "expira_em", nullable = false)
    private LocalDateTime expiraEm;

    @Column(name = "substituido_em")
    private LocalDateTime substituidoEm;

    protected TokenDeRenovacaoJpaEntity() {
    }

    static TokenDeRenovacaoJpaEntity deDominio(TokenDeRenovacao token) {
        var entidade = new TokenDeRenovacaoJpaEntity();
        entidade.hash = token.hash();
        entidade.usuarioId = token.usuarioId();
        entidade.sessao = token.sessao();
        entidade.sessaoIniciadaEm = paraBanco(token.sessaoIniciadaEm());
        entidade.emitidoEm = paraBanco(token.emitidoEm());
        entidade.expiraEm = paraBanco(token.expiraEm());
        entidade.substituidoEm = token.substituidoEm() == null ? null : paraBanco(token.substituidoEm());
        return entidade;
    }

    TokenDeRenovacao paraDominio() {
        return new TokenDeRenovacao(
            hash, usuarioId, sessao,
            doBanco(sessaoIniciadaEm), doBanco(emitidoEm), doBanco(expiraEm),
            substituidoEm == null ? null : doBanco(substituidoEm)
        );
    }

    static LocalDateTime paraBanco(Instant instante) {
        return LocalDateTime.ofInstant(instante, ZoneId.systemDefault());
    }

    private static Instant doBanco(LocalDateTime instante) {
        return instante.atZone(ZoneId.systemDefault()).toInstant();
    }
}
