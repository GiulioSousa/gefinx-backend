package com.gefinx.backend.financas.aplicacao;

import com.gefinx.backend.financas.aplicacao.RelatorioService.ResumoDoMes;
import com.gefinx.backend.financas.aplicacao.RelatorioService.TotalDaCategoria;
import com.gefinx.backend.financas.dominio.Categoria;
import com.gefinx.backend.financas.dominio.MovimentoDoMes;
import com.gefinx.backend.financas.dominio.Periodo;
import com.gefinx.backend.financas.dominio.RepositorioCategoria;
import com.gefinx.backend.financas.dominio.RepositorioTransacao;
import com.gefinx.backend.financas.dominio.TipoTransacao;
import com.gefinx.backend.financas.dominio.TotalPorCategoria;
import com.gefinx.backend.financas.dominio.excecoes.RelatorioInvalidoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RelatorioServiceTest {

    private static final Long USUARIO = 1L;
    private static final YearMonth JANEIRO = YearMonth.of(2027, 1);
    private static final YearMonth MARCO = YearMonth.of(2027, 3);

    private RepositorioTransacao repositorioTransacao;
    private RepositorioCategoria repositorioCategoria;
    private CalcularSaldoService calcularSaldoService;
    private RelatorioService servico;

    @BeforeEach
    void preparar() {
        repositorioTransacao = mock(RepositorioTransacao.class);
        repositorioCategoria = mock(RepositorioCategoria.class);
        calcularSaldoService = mock(CalcularSaldoService.class);
        servico = new RelatorioService(repositorioTransacao, repositorioCategoria, calcularSaldoService);
    }

    /** Fevereiro sem lançamento aparece com zero, e o saldo atravessa o buraco sem mudar. */
    @Test
    void preencheOsMesesVaziosEAcumulaOSaldo() {
        when(calcularSaldoService.calcular(USUARIO, new Periodo(null, LocalDate.of(2026, 12, 31))))
            .thenReturn(new ResultadoSaldo(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")));
        when(repositorioTransacao.somarPorMes(USUARIO, new Periodo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31))))
            .thenReturn(List.of(
                new MovimentoDoMes(JANEIRO, new BigDecimal("500"), new BigDecimal("200")),
                new MovimentoDoMes(MARCO, BigDecimal.ZERO, new BigDecimal("1300"))
            ));

        List<ResumoDoMes> meses = servico.mensal(USUARIO, JANEIRO, MARCO);

        assertThat(meses).extracting(ResumoDoMes::mes).containsExactly(JANEIRO, YearMonth.of(2027, 2), MARCO);
        assertThat(meses).extracting(ResumoDoMes::saldoAoFim)
            .usingElementComparator(BigDecimal::compareTo)
            .containsExactly(new BigDecimal("1300"), new BigDecimal("1300"), BigDecimal.ZERO);
        assertThat(meses.get(1).resultado()).isEqualByComparingTo("0");
        assertThat(meses.get(2).resultado()).isEqualByComparingTo("-1300");
    }

    /**
     * Janeiro teve R$ 800 de receita, dos quais R$ 300 da abertura de uma conta: no relatório a
     * receita é 500 e o resultado 300, mas o saldo sobe os 600, porque o dinheiro existe.
     */
    @Test
    void aAberturaDeContaSaiDasReceitasMasFicaNoSaldo() {
        when(calcularSaldoService.calcular(USUARIO, new Periodo(null, LocalDate.of(2026, 12, 31))))
            .thenReturn(new ResultadoSaldo(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")));
        Periodo janeiro = new Periodo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31));
        when(repositorioTransacao.somarPorMes(USUARIO, janeiro)).thenReturn(List.of(
            new MovimentoDoMes(JANEIRO, new BigDecimal("800"), new BigDecimal("200"))
        ));
        when(repositorioCategoria.buscarPorNomeTipoUsuario(ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, USUARIO))
            .thenReturn(Optional.of(new Categoria(9L, ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, USUARIO)));
        when(repositorioTransacao.somarReceitasPorMesNaCategoria(USUARIO, 9L, janeiro))
            .thenReturn(Map.of(JANEIRO, new BigDecimal("300")));

        ResumoDoMes mes = servico.mensal(USUARIO, JANEIRO, JANEIRO).getFirst();

        assertThat(mes.receitas()).isEqualByComparingTo("500");
        assertThat(mes.resultado()).isEqualByComparingTo("300");
        assertThat(mes.saldoAoFim()).isEqualByComparingTo("1600");
    }

    @Test
    void aAberturaDeContaNaoApareceNasCategoriasDeReceita() {
        when(repositorioCategoria.buscarPorNomeTipoUsuario(ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, USUARIO))
            .thenReturn(Optional.of(new Categoria(9L, ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, USUARIO)));
        when(repositorioCategoria.listarPorUsuario(USUARIO)).thenReturn(List.of(
            new Categoria(9L, ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, USUARIO),
            new Categoria(3L, "Trabalho", TipoTransacao.RECEITA, USUARIO)
        ));
        when(repositorioTransacao.somarPorCategoria(eq(USUARIO), eq(TipoTransacao.RECEITA), any())).thenReturn(List.of(
            new TotalPorCategoria(9L, new BigDecimal("5000")),
            new TotalPorCategoria(3L, new BigDecimal("2000"))
        ));

        assertThat(servico.porCategoria(USUARIO, JANEIRO, TipoTransacao.RECEITA))
            .extracting(TotalDaCategoria::nome).containsExactly("Trabalho");
    }

    @Test
    void recusaMesesInvertidosOuDemais() {
        assertThatThrownBy(() -> servico.mensal(USUARIO, MARCO, JANEIRO)).isInstanceOf(RelatorioInvalidoException.class);
        assertThatThrownBy(() -> servico.mensal(USUARIO, JANEIRO, JANEIRO.plusMonths(RelatorioService.MAXIMO_DE_MESES)))
            .isInstanceOf(RelatorioInvalidoException.class);
        verifyNoInteractions(repositorioTransacao, calcularSaldoService);
    }

    @Test
    void vinteEQuatroMesesCabem() {
        when(calcularSaldoService.calcular(eq(USUARIO), any()))
            .thenReturn(new ResultadoSaldo(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        assertThat(servico.mensal(USUARIO, JANEIRO, JANEIRO.plusMonths(RelatorioService.MAXIMO_DE_MESES - 1)))
            .hasSize(RelatorioService.MAXIMO_DE_MESES);
    }

    @Test
    void categoriasDoMaiorParaOMenorComONome() {
        when(repositorioCategoria.listarPorUsuario(USUARIO)).thenReturn(List.of(
            new Categoria(7L, "Lazer", TipoTransacao.DESPESA, USUARIO),
            new Categoria(8L, "Mercado", TipoTransacao.DESPESA, USUARIO)
        ));
        when(repositorioTransacao.somarPorCategoria(eq(USUARIO), eq(TipoTransacao.DESPESA), any())).thenReturn(List.of(
            new TotalPorCategoria(7L, new BigDecimal("50")),
            new TotalPorCategoria(8L, new BigDecimal("200"))
        ));

        List<TotalDaCategoria> totais = servico.porCategoria(USUARIO, JANEIRO, TipoTransacao.DESPESA);

        assertThat(totais).extracting(TotalDaCategoria::nome).containsExactly("Mercado", "Lazer");
        assertThat(totais.getFirst().mediaAnterior()).as("sem movimento antes, sem média").isNull();
        assertThat(totais.getFirst().mesesNaMedia()).isZero();
    }

    @Test
    void aMediaDivideSoPelosMesesComMovimento() {
        when(repositorioCategoria.listarPorUsuario(USUARIO)).thenReturn(List.of(
            new Categoria(7L, "Lazer", TipoTransacao.DESPESA, USUARIO),
            new Categoria(8L, "Mercado", TipoTransacao.DESPESA, USUARIO)
        ));
        Periodo anteriores = new Periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31));
        // Outubro sem nada lançado: a média de três meses divide por dois.
        when(repositorioTransacao.somarPorMes(USUARIO, anteriores)).thenReturn(List.of(
            new MovimentoDoMes(YearMonth.of(2026, 11), new BigDecimal("1000"), new BigDecimal("300")),
            new MovimentoDoMes(YearMonth.of(2026, 12), BigDecimal.ZERO, new BigDecimal("101"))
        ));
        when(repositorioTransacao.somarPorCategoria(USUARIO, TipoTransacao.DESPESA, anteriores)).thenReturn(List.of(
            new TotalPorCategoria(8L, new BigDecimal("401"))
        ));
        when(repositorioTransacao.somarPorCategoria(USUARIO, TipoTransacao.DESPESA,
            new Periodo(JANEIRO.atDay(1), JANEIRO.atEndOfMonth()))).thenReturn(List.of(
            new TotalPorCategoria(7L, new BigDecimal("50")),
            new TotalPorCategoria(8L, new BigDecimal("200"))
        ));

        List<TotalDaCategoria> totais = servico.porCategoria(USUARIO, JANEIRO, TipoTransacao.DESPESA);

        assertThat(totais.get(0).nome()).isEqualTo("Mercado");
        assertThat(totais.get(0).mediaAnterior()).isEqualByComparingTo("200.50");
        assertThat(totais.get(0).mesesNaMedia()).isEqualTo(2);
        assertThat(totais.get(1).mediaAnterior()).as("sem gasto antes, a média é zero").isEqualByComparingTo("0");
    }

    @Test
    void transferenciaNaoTemCategoria() {
        assertThatThrownBy(() -> servico.porCategoria(USUARIO, JANEIRO, TipoTransacao.TRANSFERENCIA))
            .isInstanceOf(RelatorioInvalidoException.class);
    }
}
