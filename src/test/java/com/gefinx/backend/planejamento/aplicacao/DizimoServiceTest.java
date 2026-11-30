package com.gefinx.backend.planejamento.aplicacao;

import com.gefinx.backend.planejamento.dominio.CategoriaDoPlanejamento;
import com.gefinx.backend.planejamento.dominio.DizimoDoMes;
import com.gefinx.backend.planejamento.dominio.FonteDeSaldo;
import com.gefinx.backend.planejamento.dominio.Lancamento;
import com.gefinx.backend.planejamento.dominio.PagamentoLancado;
import com.gefinx.backend.planejamento.dominio.RegistroDePagamento;
import com.gefinx.backend.planejamento.dominio.RepositorioDizimo;
import com.gefinx.backend.planejamento.dominio.excecoes.RecursoNaoEncontradoNoPlanejamentoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DizimoServiceTest {

    private static final Long USUARIO = 1L;
    private static final Long BANCO = 10L;
    private static final Long ESPECIE = 11L;
    private static final Long TRABALHO = 30L;
    private static final Long ABERTURA = 31L;
    private static final Long COMBUSTIVEL = 20L;
    private static final Long LAZER = 21L;
    private static final Long CATEGORIA_DO_DIZIMO = 22L;
    private static final YearMonth DEZEMBRO = YearMonth.of(2026, 12);
    private static final LocalDate DIA_15 = LocalDate.of(2026, 12, 15);
    /** 15/12/2026, meio-dia em São Paulo. */
    private static final Instant AGORA = Instant.parse("2026-12-15T15:00:00Z");

    private RepositorioDizimo repositorio;
    private FonteDeSaldo fonteDeSaldo;
    private RegistroDePagamento registroDePagamento;
    private DizimoService servico;

    @BeforeEach
    void preparar() {
        repositorio = mock(RepositorioDizimo.class);
        fonteDeSaldo = mock(FonteDeSaldo.class);
        registroDePagamento = mock(RegistroDePagamento.class);
        servico = new DizimoService(repositorio, fonteDeSaldo, registroDePagamento,
            Clock.fixed(AGORA, ZoneId.of("America/Sao_Paulo")));
        when(repositorio.inicio(USUARIO)).thenReturn(Optional.of(DEZEMBRO));
        when(fonteDeSaldo.categoriaDeAbertura(USUARIO)).thenReturn(Optional.of(ABERTURA));
        when(fonteDeSaldo.listarCategoriasDeDespesa(USUARIO)).thenReturn(List.of(
            new CategoriaDoPlanejamento(COMBUSTIVEL, "Combustível"),
            new CategoriaDoPlanejamento(LAZER, "Lazer"),
            new CategoriaDoPlanejamento(CATEGORIA_DO_DIZIMO, "Dízimo")
        ));
    }

    @Test
    void todasAsContasEntramEAAberturaFicaDeFora() {
        when(fonteDeSaldo.receitasLancadas(USUARIO, DEZEMBRO.atDay(1), DIA_15)).thenReturn(List.of(
            lancamento(1L, "2000.00", BANCO, TRABALHO),
            lancamento(2L, "500.00", ESPECIE, TRABALHO),
            lancamento(3L, "9000.00", BANCO, ABERTURA)
        ));

        DizimoDoMes dezembro = servico.meses(USUARIO).getFirst();

        assertThat(dezembro.receitas()).isEqualByComparingTo("2500.00");
        assertThat(dezembro.devido()).isEqualByComparingTo("250.00");
    }

    @Test
    void soAsCategoriasEscolhidasDescontamEAsFracoesNao() {
        when(repositorio.categoriasDeduzidas(USUARIO)).thenReturn(Set.of(COMBUSTIVEL, CATEGORIA_DO_DIZIMO));
        when(repositorio.pagamentos(USUARIO)).thenReturn(Map.of(7L, DEZEMBRO));
        when(fonteDeSaldo.receitasLancadas(USUARIO, DEZEMBRO.atDay(1), DIA_15)).thenReturn(List.of(
            lancamento(1L, "3000.00", BANCO, TRABALHO)
        ));
        when(fonteDeSaldo.despesasLancadas(USUARIO, DEZEMBRO.atDay(1), DIA_15)).thenReturn(List.of(
            lancamento(4L, "400.00", ESPECIE, COMBUSTIVEL),
            lancamento(5L, "250.00", BANCO, LAZER),
            lancamento(7L, "100.00", BANCO, CATEGORIA_DO_DIZIMO)
        ));
        when(fonteDeSaldo.pagamentos(USUARIO, Set.of(7L))).thenReturn(List.of(
            new PagamentoLancado(7L, new BigDecimal("100.00"), DIA_15, "Banco", "Dízimo")
        ));

        DizimoDoMes dezembro = servico.meses(USUARIO).getFirst();

        assertThat(dezembro.deducoes()).isEqualByComparingTo("400.00");
        assertThat(dezembro.devido()).isEqualByComparingTo("260.00");
        assertThat(dezembro.pago()).isEqualByComparingTo("100.00");
        assertThat(dezembro.restante()).isEqualByComparingTo("160.00");
    }

    @Test
    void semAtivacaoOuComInicioFuturoNaoHaDizimo() {
        when(repositorio.inicio(USUARIO)).thenReturn(Optional.empty());
        assertThat(servico.meses(USUARIO)).isEmpty();

        when(repositorio.inicio(USUARIO)).thenReturn(Optional.of(YearMonth.of(2027, 1)));
        assertThat(servico.meses(USUARIO)).isEmpty();
        verify(fonteDeSaldo, never()).receitasLancadas(anyLong(), any(), any());
    }

    @Test
    void pagarLancaAFracaoELigaAoMes() {
        when(registroDePagamento.registrar(USUARIO, "Dízimo", new BigDecimal("50.00"), DIA_15, CATEGORIA_DO_DIZIMO, BANCO))
            .thenReturn(99L);

        Long transacaoId = servico.pagar(USUARIO, DEZEMBRO, "Dízimo", new BigDecimal("50.00"), DIA_15,
            CATEGORIA_DO_DIZIMO, BANCO);

        assertThat(transacaoId).isEqualTo(99L);
        verify(repositorio).registrarPagamento(USUARIO, 99L, DEZEMBRO);
    }

    @Test
    void naoPagaMesFuturoNemAntesDoInicioNemSemAtivacao() {
        assertThatThrownBy(() -> pagarEm(YearMonth.of(2027, 1)))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        assertThatThrownBy(() -> pagarEm(YearMonth.of(2026, 11)))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);

        when(repositorio.inicio(USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pagarEm(DEZEMBRO))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(registroDePagamento, never()).registrar(anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void desfazerSoAlcancaFracaoDoDizimo() {
        when(repositorio.filtrarPagamentos(USUARIO, List.of(5L))).thenReturn(Set.of());

        assertThatThrownBy(() -> servico.desfazerPagamento(USUARIO, 5L))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(registroDePagamento, never()).desfazer(anyLong(), anyLong());

        when(repositorio.filtrarPagamentos(USUARIO, List.of(7L))).thenReturn(Set.of(7L));
        servico.desfazerPagamento(USUARIO, 7L);
        verify(registroDePagamento).desfazer(USUARIO, 7L);
    }

    @Test
    void configurarRecusaCategoriaQueNaoEDeDespesaDoUsuario() {
        assertThatThrownBy(() -> servico.configurar(USUARIO, DEZEMBRO, Set.of(COMBUSTIVEL, TRABALHO)))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(repositorio, never()).definirInicio(anyLong(), any());

        servico.configurar(USUARIO, DEZEMBRO, Set.of(COMBUSTIVEL));
        verify(repositorio).definirInicio(USUARIO, DEZEMBRO);
        verify(repositorio).substituirCategoriasDeduzidas(USUARIO, Set.of(COMBUSTIVEL));
    }

    private void pagarEm(YearMonth mes) {
        servico.pagar(USUARIO, mes, "Dízimo", new BigDecimal("50.00"), DIA_15, CATEGORIA_DO_DIZIMO, BANCO);
    }

    private static Lancamento lancamento(Long id, String valor, Long conta, Long categoria) {
        return new Lancamento(id, new BigDecimal(valor), DIA_15, conta, categoria);
    }
}
