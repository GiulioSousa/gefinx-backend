package com.gefinx.backend.planejamento.dominio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DizimoDoMesTest {

    private static final YearMonth DEZEMBRO = YearMonth.of(2026, 12);
    private static final YearMonth JANEIRO = YearMonth.of(2027, 1);

    @Test
    void dezPorCentoDasReceitasMenosAsDeducoes() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(DEZEMBRO, valor("5000.00"), valor("1200.00"), List.of());

        assertThat(dizimo.base()).isEqualByComparingTo("3800.00");
        assertThat(dizimo.devido()).isEqualByComparingTo("380.00");
        assertThat(dizimo.restante()).isEqualByComparingTo("380.00");
        assertThat(dizimo.quitado()).isFalse();
    }

    @Test
    void arredondaNoCentavoPelaRegraComum() {
        assertThat(DizimoDoMes.calcular(DEZEMBRO, valor("123.45"), BigDecimal.ZERO, List.of()).devido())
            .isEqualByComparingTo("12.35");
        assertThat(DizimoDoMes.calcular(DEZEMBRO, valor("123.44"), BigDecimal.ZERO, List.of()).devido())
            .isEqualByComparingTo("12.34");
    }

    @Test
    void baseNegativaEZeroSemCredito() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(DEZEMBRO, valor("100.00"), valor("300.00"), List.of());

        assertThat(dizimo.base()).isEqualByComparingTo("0");
        assertThat(dizimo.devido()).isEqualByComparingTo("0");
        assertThat(dizimo.quitado()).isTrue();
    }

    @Test
    void asFracoesAbatemORestante() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(DEZEMBRO, valor("3000.00"), BigDecimal.ZERO, List.of(
            fracao(1L, "100.00"), fracao(2L, "50.00")
        ));

        assertThat(dizimo.pago()).isEqualByComparingTo("150.00");
        assertThat(dizimo.restante()).isEqualByComparingTo("150.00");
        assertThat(dizimo.getValor()).isEqualByComparingTo("150.00");
    }

    @Test
    void oQuePassaDoDevidoFicaComoOferta() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(DEZEMBRO, valor("1000.00"), BigDecimal.ZERO, List.of(
            fracao(1L, "150.00")
        ));

        assertThat(dizimo.pago()).isEqualByComparingTo("150.00");
        assertThat(dizimo.restante()).isEqualByComparingTo("0");
        assertThat(dizimo.quitado()).isTrue();
    }

    @Test
    void venceNoUltimoDiaDoMesSemId() {
        DizimoDoMes dizimo = DizimoDoMes.calcular(YearMonth.of(2027, 2), valor("10.00"), BigDecimal.ZERO, List.of());

        assertThat(dizimo.getPrazo()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(dizimo.getId()).isNull();
        assertThat(dizimo.getDescricao()).isEqualTo("Dízimo de fevereiro/2027");
    }

    @Test
    void umMesPorVezDoInicioAoMesDeHoje() {
        List<Lancamento> receitas = List.of(
            lancamento(1L, "1000.00", LocalDate.of(2026, 11, 30)),
            lancamento(2L, "2000.00", LocalDate.of(2026, 12, 5)),
            lancamento(3L, "500.00", LocalDate.of(2026, 12, 31)),
            lancamento(4L, "800.00", LocalDate.of(2027, 1, 2))
        );
        List<Lancamento> deducoes = List.of(lancamento(5L, "300.00", LocalDate.of(2026, 12, 10)));

        List<DizimoDoMes> meses = DizimoDoMes.calcularMeses(
            DEZEMBRO, LocalDate.of(2027, 1, 15), receitas, deducoes,
            Map.of(DEZEMBRO, List.of(fracao(9L, "100.00")))
        );

        assertThat(meses).extracting(DizimoDoMes::mes).containsExactly(DEZEMBRO, JANEIRO);
        assertThat(meses.get(0).receitas()).isEqualByComparingTo("2500.00");
        assertThat(meses.get(0).devido()).isEqualByComparingTo("220.00");
        assertThat(meses.get(1).devido()).isEqualByComparingTo("80.00");
        assertThat(meses.get(1).pagamentos()).isEmpty();
    }

    @Test
    void oQueNaoFoiPagoPassaParaOMesSeguinte() {
        List<Lancamento> receitas = List.of(
            lancamento(1L, "2200.00", LocalDate.of(2026, 12, 5)),
            lancamento(2L, "800.00", LocalDate.of(2027, 1, 2))
        );

        List<DizimoDoMes> meses = DizimoDoMes.calcularMeses(
            DEZEMBRO, LocalDate.of(2027, 1, 15), receitas, List.of(),
            Map.of(DEZEMBRO, List.of(fracao(9L, "100.00")), JANEIRO, List.of(fracao(10L, "50.00")))
        );

        DizimoDoMes dezembro = meses.get(0);
        assertThat(dezembro.anterior()).isEqualByComparingTo("0");
        assertThat(dezembro.levado()).isEqualByComparingTo("120.00");
        assertThat(dezembro.restante()).isEqualByComparingTo("0");
        assertThat(dezembro.quitado()).isTrue();

        DizimoDoMes janeiro = meses.get(1);
        assertThat(janeiro.anterior()).isEqualByComparingTo("120.00");
        assertThat(janeiro.restante()).isEqualByComparingTo("150.00");
        assertThat(janeiro.levado()).isEqualByComparingTo("0");
        assertThat(janeiro.getValor()).isEqualByComparingTo("150.00");
    }

    @Test
    void oAcumuladoAtravessaVariosMeses() {
        YearMonth novembro = YearMonth.of(2026, 11);
        List<Lancamento> receitas = List.of(
            lancamento(1L, "1000.00", LocalDate.of(2026, 11, 5)),
            lancamento(2L, "1000.00", LocalDate.of(2026, 12, 5)),
            lancamento(3L, "1000.00", LocalDate.of(2027, 1, 5))
        );

        List<DizimoDoMes> meses = DizimoDoMes.calcularMeses(
            novembro, LocalDate.of(2027, 1, 15), receitas, List.of(), Map.of());

        assertThat(meses).extracting(DizimoDoMes::levado)
            .usingElementComparator(BigDecimal::compareTo)
            .containsExactly(valor("100.00"), valor("200.00"), BigDecimal.ZERO);
        assertThat(meses.get(2).restante()).isEqualByComparingTo("300.00");
    }

    @Test
    void ofertaNoMesNaoAbateOSeguinte() {
        List<Lancamento> receitas = List.of(
            lancamento(1L, "1000.00", LocalDate.of(2026, 12, 5)),
            lancamento(2L, "1000.00", LocalDate.of(2027, 1, 5))
        );

        List<DizimoDoMes> meses = DizimoDoMes.calcularMeses(
            DEZEMBRO, LocalDate.of(2027, 1, 15), receitas, List.of(),
            Map.of(DEZEMBRO, List.of(fracao(9L, "250.00")))
        );

        assertThat(meses.get(0).levado()).isEqualByComparingTo("0");
        assertThat(meses.get(1).anterior()).isEqualByComparingTo("0");
        assertThat(meses.get(1).restante()).isEqualByComparingTo("100.00");
    }

    @Test
    void pagarOAcumuladoNoMesDeHojeQuita() {
        DizimoDoMes janeiro = DizimoDoMes.calcular(
            JANEIRO, valor("1000.00"), BigDecimal.ZERO, valor("120.00"), List.of(fracao(9L, "220.00")));

        assertThat(janeiro.restante()).isEqualByComparingTo("0");
        assertThat(janeiro.quitado()).isTrue();
    }

    @Test
    void inicioDepoisDeHojeNaoTemMes() {
        assertThat(DizimoDoMes.calcularMeses(DEZEMBRO, LocalDate.of(2026, 11, 28), List.of(), List.of(), Map.of()))
            .isEmpty();
    }

    private static BigDecimal valor(String valor) {
        return new BigDecimal(valor);
    }

    private static Lancamento lancamento(Long id, String valor, LocalDate data) {
        return new Lancamento(id, valor(valor), data, 10L, 20L);
    }

    private static PagamentoLancado fracao(Long id, String valor) {
        return new PagamentoLancado(id, valor(valor), LocalDate.of(2026, 12, 15), "Banco", "Dízimo");
    }
}
