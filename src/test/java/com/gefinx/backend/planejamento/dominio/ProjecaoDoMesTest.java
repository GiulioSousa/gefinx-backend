package com.gefinx.backend.planejamento.dominio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Sábado, 26/09/2026: até o dia 30 faltam quatro dias de trabalho (26, 28, 29 e 30) e quatro dias depois de hoje. */
class ProjecaoDoMesTest {

    private static final LocalDate SABADO = LocalDate.of(2026, 9, 26);
    private static final LocalDate FIM_DO_MES = LocalDate.of(2026, 9, 30);
    private static final LocalDate DIA_20 = LocalDate.of(2026, 10, 20);

    /** R$ 1.000 em 30 dias, em 20 dias com gasto: 50 na meta, mas 33,33 por dia do calendário. */
    private static final CustoDiario MIL_NO_MES = new CustoDiario(
        SABADO.minusDays(30), SABADO.minusDays(1), new BigDecimal("1000.00"), new BigDecimal("50.00"), List.of());

    /**
     * Saldo 1.000, luz de 200 neste mês e cartão de 1.300 no outro. A meta é 500 / 20 = 25, mais 50
     * do custo. Sem receitas: 1000 − 200 − 133,33. Com a meta: mais 4 × 75.
     */
    @Test
    void somaCadaParcelaESoContaAsPlanejadasDoMes() {
        ProjecaoDoMes projecao = projetar(SABADO, "1000.00", "0", MIL_NO_MES, List.of(),
            despesa(1L, "200.00", FIM_DO_MES), despesa(2L, "1300.00", DIA_20));

        assertThat(projecao.fim()).isEqualTo(FIM_DO_MES);
        assertThat(projecao.planejadas()).isEqualByComparingTo("200.00");
        assertThat(projecao.diasDeGasto()).isEqualTo(4);
        assertThat(projecao.gastoDoDiaADia()).isEqualByComparingTo("133.33");
        assertThat(projecao.semNovasReceitas()).isEqualByComparingTo("666.67");
        assertThat(projecao.diasDeTrabalho()).isEqualTo(4);
        assertThat(projecao.metaPorDia()).isEqualByComparingTo("75.00");
        assertThat(projecao.ganho()).isEqualByComparingTo("300.00");
        assertThat(projecao.comAMeta()).isEqualByComparingTo("966.67");
    }

    /** A atrasada de 100, sem saldo, é a meta inteira de hoje. Ganha uma vez, não é pedida de novo. */
    @Test
    void oPendenteEntraUmaVezENaoPorDia() {
        ProjecaoDoMes projecao = projetar(SABADO, "0", "0", null, List.of(), despesa(1L, "100.00", SABADO.minusDays(3)));

        assertThat(projecao.pendente()).isEqualByComparingTo("100.00");
        assertThat(projecao.metaPorDia()).isEqualByComparingTo("0");
        assertThat(projecao.ganho()).isEqualByComparingTo("100.00");
        assertThat(projecao.semNovasReceitas()).isEqualByComparingTo("-100.00");
        assertThat(projecao.comAMeta()).isEqualByComparingTo("0");
    }

    /**
     * Dízimo de 100 sobre 1.000 de receita. O cartão de 1.300 pede 400 / 20 = 20 por dia; os 80
     * ganhos geram mais 8 de dízimo.
     */
    @Test
    void oGanhoTambemGeraDizimo() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(
            YearMonth.of(2026, 9), new BigDecimal("1000.00"), BigDecimal.ZERO, List.of());

        ProjecaoDoMes projecao = projetar(SABADO, "1000.00", "0", null, List.of(dizimo), despesa(1L, "1300.00", DIA_20));

        assertThat(projecao.dizimo()).isEqualByComparingTo("100.00");
        assertThat(projecao.semNovasReceitas()).isEqualByComparingTo("900.00");
        assertThat(projecao.ganho()).isEqualByComparingTo("80.00");
        assertThat(projecao.dizimoDoGanho()).isEqualByComparingTo("8.00");
        assertThat(projecao.comAMeta()).isEqualByComparingTo("972.00");
    }

    @Test
    void oAgendadoSomaAoSaldo() {
        ProjecaoDoMes projecao = projetar(SABADO, "1000.00", "-250.00", null, List.of());

        assertThat(projecao.semNovasReceitas()).isEqualByComparingTo("750.00");
        assertThat(projecao.comAMeta()).isEqualByComparingTo("750.00");
    }

    @Test
    void noUltimoDiaSoFaltaODiaDeHoje() {
        ProjecaoDoMes projecao = projetar(FIM_DO_MES, "1000.00", "0", MIL_NO_MES, List.of());

        assertThat(projecao.diasDeGasto()).isZero();
        assertThat(projecao.gastoDoDiaADia()).isEqualByComparingTo("0");
        assertThat(projecao.diasDeTrabalho()).isEqualTo(1);
        assertThat(projecao.comAMeta()).isEqualByComparingTo("1050.00");
    }

    /** 31/10/2026 em período sem trabalho: a meta existe, mas não há mais dia neste mês para ganhá-la. */
    @Test
    void semDiaDeTrabalhoNaoHaGanho() {
        LocalDate ultimo = LocalDate.of(2026, 10, 31);
        CalendarioDeTrabalho deFolga = CalendarioDeTrabalho.comFeriadosNacionais(
            java.util.Set.of(), List.of(new PeriodoSemTrabalho(1L, ultimo, ultimo, "Viagem")));
        PlanoDePagamento plano = PlanoDePagamento.calcular(ultimo, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO,
            MIL_NO_MES, List.of(), List.of(), deFolga);

        ProjecaoDoMes projecao = ProjecaoDoMes.calcular(plano, BigDecimal.ZERO, deFolga);

        assertThat(projecao.diasDeTrabalho()).isZero();
        assertThat(projecao.ganho()).isEqualByComparingTo("0");
        assertThat(projecao.comAMeta()).isEqualByComparingTo("10");
    }

    private static ProjecaoDoMes projetar(
        LocalDate hoje, String saldo, String agendado, CustoDiario custo, List<DizimoDoMes> dizimos, DespesaPlanejada... despesas
    ) {
        CalendarioDeTrabalho calendario = CalendarioDeTrabalho.SEGUNDA_A_SABADO;
        PlanoDePagamento plano = PlanoDePagamento.calcular(hoje, new BigDecimal(saldo), new BigDecimal(saldo),
            BigDecimal.ZERO, custo, List.of(despesas), dizimos, calendario);
        return ProjecaoDoMes.calcular(plano, new BigDecimal(agendado), calendario);
    }

    private static DespesaPlanejada despesa(Long id, String valor, LocalDate prazo) {
        return DespesaPlanejada.reconstituida()
            .id(id)
            .descricao("Despesa " + id)
            .valor(new BigDecimal(valor))
            .prazo(prazo)
            .usuarioId(1L)
            .criar();
    }
}
