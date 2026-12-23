package com.gefinx.backend.planejamento.dominio;

import com.gefinx.backend.planejamento.dominio.Pontualidade.Contagem;
import com.gefinx.backend.planejamento.dominio.Pontualidade.PorEtiqueta;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PontualidadeTest {

    private static final LocalDate PRAZO = LocalDate.of(2026, 9, 10);
    private static final Long NUBANK = 1L;
    private static final Long CASA = 2L;

    @Test
    void separaNoPrazoComAtrasoEVencidas() {
        Pontualidade pontualidade = Pontualidade.calcular(
            List.of(paga(0), paga(-4), paga(3), paga(5)), List.of(despesa(null)));

        assertThat(pontualidade.total()).isEqualTo(new Contagem(2, 2, 1, 8));
    }

    /** A de duas etiquetas conta nas duas; a de maior número vem antes, e as sem etiqueta no fim. */
    @Test
    void agrupaPorEtiqueta() {
        Pontualidade pontualidade = Pontualidade.calcular(
            List.of(paga(0, NUBANK, CASA), paga(2, CASA), paga(0), paga(0), paga(0)), List.of(despesa(null, CASA)));

        assertThat(pontualidade.total().despesas()).isEqualTo(6);
        assertThat(pontualidade.etiquetas()).containsExactly(
            new PorEtiqueta(CASA, new Contagem(1, 1, 1, 2)),
            new PorEtiqueta(NUBANK, new Contagem(1, 0, 0, 0)),
            new PorEtiqueta(null, new Contagem(3, 0, 0, 0))
        );
    }

    @Test
    void aPagaSemTransacaoNaoConta() {
        Pontualidade pontualidade = Pontualidade.calcular(
            List.of(new DespesaPaga(despesa(9L), Optional.empty())), List.of());

        assertThat(pontualidade.total().despesas()).isZero();
        assertThat(pontualidade.etiquetas()).isEmpty();
    }

    private static DespesaPaga paga(int diasDepoisDoPrazo, Long... etiquetas) {
        return new DespesaPaga(despesa(9L, etiquetas), Optional.of(
            new PagamentoLancado(9L, BigDecimal.TEN, PRAZO.plusDays(diasDepoisDoPrazo), "Banco", "Moradia")));
    }

    private static DespesaPlanejada despesa(Long transacaoId, Long... etiquetas) {
        return DespesaPlanejada.reconstituida()
            .id(5L)
            .descricao("Despesa")
            .valor(BigDecimal.TEN)
            .prazo(PRAZO)
            .usuarioId(1L)
            .transacaoId(transacaoId)
            .etiquetas(new Etiquetas(List.of(etiquetas)))
            .criar();
    }
}
