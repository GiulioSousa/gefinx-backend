package com.gefinx.backend.usuarios.dominio;

import com.gefinx.backend.usuarios.dominio.TokenDeRenovacao.Situacao;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TokenDeRenovacaoTest {

    private static final Duration INATIVIDADE = Duration.ofDays(30);
    private static final Duration TETO = Duration.ofDays(90);
    private static final Instant LOGIN = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    void noComecoDaSessaoOPrazoEhAInatividade() {
        assertThat(TokenDeRenovacao.prazo(LOGIN, LOGIN, INATIVIDADE, TETO))
            .isEqualTo(LOGIN.plus(INATIVIDADE));
    }

    @Test
    void cadaRenovacaoEmpurraOPrazo() {
        Instant renovacao = LOGIN.plus(Duration.ofDays(20));

        assertThat(TokenDeRenovacao.prazo(LOGIN, renovacao, INATIVIDADE, TETO))
            .isEqualTo(renovacao.plus(INATIVIDADE));
    }

    /** Sem o teto, uma sessão usada todo dia nunca acabaria, nem uma copiada. */
    @Test
    void pertoDoTetoOPrazoParaNoTeto() {
        Instant renovacao = LOGIN.plus(Duration.ofDays(80));

        assertThat(TokenDeRenovacao.prazo(LOGIN, renovacao, INATIVIDADE, TETO))
            .isEqualTo(LOGIN.plus(TETO));
    }

    @Test
    void valeAteOPrazo() {
        TokenDeRenovacao token = token(LOGIN.plus(INATIVIDADE), null);

        assertThat(token.situacaoEm(LOGIN.plus(Duration.ofDays(29)))).isEqualTo(Situacao.VALIDO);
        assertThat(token.situacaoEm(LOGIN.plus(INATIVIDADE))).isEqualTo(Situacao.EXPIRADO);
    }

    /** Duas abas renovando juntas: a segunda chega com o token que a primeira acabou de trocar. */
    @Test
    void trocadoHaPoucoEhCorridaEntreAbas() {
        Instant troca = LOGIN.plus(Duration.ofMinutes(15));
        TokenDeRenovacao token = token(LOGIN.plus(INATIVIDADE), troca);

        assertThat(token.situacaoEm(troca.plusSeconds(2))).isEqualTo(Situacao.CONCORRENTE);
        assertThat(token.situacaoEm(troca.plus(TokenDeRenovacao.TOLERANCIA_DE_CONCORRENCIA)))
            .isEqualTo(Situacao.CONCORRENTE);
    }

    @Test
    void trocadoHaMaisTempoEhCopia() {
        Instant troca = LOGIN.plus(Duration.ofMinutes(15));
        TokenDeRenovacao token = token(LOGIN.plus(INATIVIDADE), troca);

        assertThat(token.situacaoEm(troca.plus(TokenDeRenovacao.TOLERANCIA_DE_CONCORRENCIA).plusMillis(1)))
            .isEqualTo(Situacao.REUSADO);
    }

    /** Uma cópia que reaparece depois de vencida ainda denuncia o roubo. */
    @Test
    void aCopiaEhDetectadaMesmoDepoisDoPrazo() {
        Instant troca = LOGIN.plus(Duration.ofMinutes(15));
        TokenDeRenovacao token = token(LOGIN.plus(INATIVIDADE), troca);

        assertThat(token.situacaoEm(LOGIN.plus(Duration.ofDays(60)))).isEqualTo(Situacao.REUSADO);
    }

    private static TokenDeRenovacao token(Instant expiraEm, Instant substituidoEm) {
        return new TokenDeRenovacao("a".repeat(64), 1L, UUID.randomUUID(), LOGIN, LOGIN, expiraEm, substituidoEm);
    }
}
