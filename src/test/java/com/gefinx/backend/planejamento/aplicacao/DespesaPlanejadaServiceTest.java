package com.gefinx.backend.planejamento.aplicacao;

import com.gefinx.backend.planejamento.dominio.DesfechoDaProxima;
import com.gefinx.backend.planejamento.dominio.DespesaPaga;
import com.gefinx.backend.planejamento.dominio.CorDaEtiqueta;
import com.gefinx.backend.planejamento.dominio.DespesaPlanejada;
import com.gefinx.backend.planejamento.dominio.Etiqueta;
import com.gefinx.backend.planejamento.dominio.FonteDeSaldo;
import com.gefinx.backend.planejamento.dominio.PagamentoLancado;
import com.gefinx.backend.planejamento.dominio.Pagina;
import com.gefinx.backend.planejamento.dominio.Recorrencia;
import com.gefinx.backend.planejamento.dominio.RegistroDePagamento;
import com.gefinx.backend.planejamento.dominio.RepositorioDespesaPlanejada;
import com.gefinx.backend.planejamento.dominio.RepositorioEtiquetas;
import com.gefinx.backend.planejamento.dominio.excecoes.EtiquetaRecusadaException;
import com.gefinx.backend.planejamento.dominio.excecoes.PagamentoNaoDesfeitoException;
import com.gefinx.backend.planejamento.dominio.excecoes.RecursoNaoEncontradoNoPlanejamentoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DespesaPlanejadaServiceTest {

    private static final Long USUARIO = 1L;
    private static final Long OUTRO_USUARIO = 2L;
    private static final Long DESPESA = 5L;
    private static final Long ETIQUETA = 3L;

    private static final Long CATEGORIA = 7L;
    private static final Long CONTA = 8L;
    private static final Long TRANSACAO = 99L;
    private static final LocalDate HOJE = LocalDate.of(2026, 9, 28);
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private RepositorioDespesaPlanejada repositorio;
    private RepositorioEtiquetas etiquetas;
    private RegistroDePagamento registroDePagamento;
    private FonteDeSaldo fonteDeSaldo;
    private DespesaPlanejadaService servico;

    @BeforeEach
    void preparar() {
        repositorio = mock(RepositorioDespesaPlanejada.class);
        etiquetas = mock(RepositorioEtiquetas.class);
        registroDePagamento = mock(RegistroDePagamento.class);
        fonteDeSaldo = mock(FonteDeSaldo.class);
        servico = new DespesaPlanejadaService(
            repositorio, etiquetas, registroDePagamento, fonteDeSaldo,
            Clock.fixed(HOJE.atStartOfDay(SAO_PAULO).plusHours(12).toInstant(), SAO_PAULO)
        );
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(
            DespesaPlanejada.reconstituida()
                .id(DESPESA)
                .descricao("Aluguel")
                .valor(new BigDecimal("1500.00"))
                .prazo(LocalDate.of(2026, 10, 10))
                .usuarioId(USUARIO)
                .criar()
        ));
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, OUTRO_USUARIO)).thenReturn(Optional.empty());
        when(etiquetas.buscarPorIdEUsuario(ETIQUETA, USUARIO)).thenReturn(Optional.of(
            new Etiqueta(ETIQUETA, "Nubank", CorDaEtiqueta.ROXO)
        ));
        when(etiquetas.buscarPorIdEUsuario(ETIQUETA, OUTRO_USUARIO)).thenReturn(Optional.empty());
    }

    @Test
    void criaComAEtiquetaDoProprioUsuario() {
        servico.criar(USUARIO, "Fone", BigDecimal.TEN, HOJE, null, null, null, List.of(ETIQUETA));

        verify(repositorio).salvar(argThat(despesa -> despesa.getEtiquetaIds().equals(List.of(ETIQUETA))));
    }

    /** A de outra pessoa é recusada como a que não existe, antes de gravar qualquer coisa. */
    @Test
    void naoCriaComEtiquetaDeOutroUsuario() {
        assertThatThrownBy(() -> servico.criar(OUTRO_USUARIO, "Fone", BigDecimal.TEN, HOJE, null, null, null, List.of(ETIQUETA)))
            .isInstanceOf(EtiquetaRecusadaException.class)
            .hasMessage("Etiqueta não encontrada");
        verify(repositorio, never()).salvar(any());
    }

    /** Basta uma das etiquetas ser alheia para recusar todas: nada é gravado pela metade. */
    @Test
    void naoEditaParaEtiquetaDeOutroUsuario() {
        when(etiquetas.buscarPorIdEUsuario(9L, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.atualizar(
            USUARIO, DESPESA, "Aluguel", BigDecimal.TEN, HOJE, null, null, null, List.of(ETIQUETA, 9L), false
        )).isInstanceOf(EtiquetaRecusadaException.class);
        verify(repositorio, never()).salvar(any());
    }

    @Test
    void naoAtualizaDespesaDeOutroUsuario() {
        assertThatThrownBy(() -> servico.atualizar(OUTRO_USUARIO, DESPESA, "Outra", BigDecimal.TEN, LocalDate.now(), null, false))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(repositorio, never()).salvar(any());
    }

    @Test
    void naoExcluiDespesaDeOutroUsuario() {
        assertThatThrownBy(() -> servico.excluir(OUTRO_USUARIO, DESPESA, false))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(repositorio, never()).excluir(anyLong());
    }

    @Test
    void pagarLancaATransacaoELigaADespesaAEla() {
        when(registroDePagamento.registrar(USUARIO, "Aluguel", new BigDecimal("1480.00"), HOJE, CATEGORIA, CONTA))
            .thenReturn(TRANSACAO);

        Long transacaoId = servico.pagar(USUARIO, DESPESA, "Aluguel", new BigDecimal("1480.00"), HOJE, CATEGORIA, CONTA);

        assertThat(transacaoId).isEqualTo(TRANSACAO);
        ArgumentCaptor<DespesaPlanejada> salva = ArgumentCaptor.forClass(DespesaPlanejada.class);
        verify(repositorio).salvar(salva.capture());
        assertThat(salva.getValue().getId()).isEqualTo(DESPESA);
        assertThat(salva.getValue().getTransacaoId()).isEqualTo(TRANSACAO);
        assertThat(salva.getValue().getValor())
            .as("o valor planejado continua o planejado; o pago mora na transação")
            .isEqualByComparingTo("1500.00");
    }

    /** Já paga, ou de outro usuário: a busca só enxerga pendentes do dono, e nada é lançado. */
    @Test
    void naoPagaDespesaQueNaoEstaPendenteParaOUsuario() {
        assertThatThrownBy(() -> servico.pagar(OUTRO_USUARIO, DESPESA, "Aluguel", BigDecimal.TEN, HOJE, CATEGORIA, CONTA))
            .isInstanceOf(RecursoNaoEncontradoNoPlanejamentoException.class);
        verify(registroDePagamento, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    /**
     * Cada paga recebe a sua transação, numa leitura só de finanças. A que perdeu a transação
     * entre as duas leituras continua na página, sem os dados do pagamento.
     */
    @Test
    void oHistoricoJuntaCadaPagaASuaTransacao() {
        DespesaPlanejada aluguel = DespesaPlanejada.reconstituida()
            .id(1L)
            .descricao("Aluguel")
            .valor(new BigDecimal("1500.00"))
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .transacaoId(10L)
            .criar();
        DespesaPlanejada luz = DespesaPlanejada.reconstituida()
            .id(2L)
            .descricao("Luz")
            .valor(new BigDecimal("80.00"))
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .transacaoId(20L)
            .criar();
        when(repositorio.listarPagasPorUsuario(USUARIO, 0, 20)).thenReturn(new Pagina<>(List.of(aluguel, luz), 0, 20, 2));
        when(fonteDeSaldo.pagamentos(USUARIO, List.of(10L, 20L))).thenReturn(List.of(
            new PagamentoLancado(10L, new BigDecimal("1480.00"), HOJE.plusDays(1), "Banco", "Moradia")
        ));

        Pagina<DespesaPaga> historico = servico.listarPagas(USUARIO, 0, 20);

        assertThat(historico.totalItens()).isEqualTo(2);
        DespesaPaga primeira = historico.itens().get(0);
        assertThat(primeira.pagamento()).hasValueSatisfying(pagamento ->
            assertThat(pagamento.valor()).isEqualByComparingTo("1480.00"));
        assertThat(primeira.pagaComAtraso()).as("pago um dia depois do prazo").isTrue();
        assertThat(historico.itens().get(1).pagamento()).isEmpty();
        assertThat(historico.itens().get(1).pagaComAtraso()).isFalse();
    }

    @Test
    void pagarNoDiaDoPrazoNaoEAtraso() {
        DespesaPlanejada despesa = DespesaPlanejada.reconstituida()
            .id(1L)
            .descricao("Aluguel")
            .valor(BigDecimal.TEN)
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .transacaoId(10L)
            .criar();

        DespesaPaga paga = new DespesaPaga(despesa, Optional.of(new PagamentoLancado(10L, BigDecimal.TEN, HOJE, "Banco", "Moradia")));

        assertThat(paga.pagaComAtraso()).isFalse();
    }

    @Test
    void pagarARecorrenteColocaAProximaNoPlano() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(new BigDecimal("600.00"))
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .recorrencia(Recorrencia.SEMANAL)
            .criar()));
        when(registroDePagamento.registrar(any(), any(), any(), any(), any(), any())).thenReturn(TRANSACAO);

        servico.pagar(USUARIO, DESPESA, "Aluguel do carro", new BigDecimal("600.00"), HOJE, CATEGORIA, CONTA);

        ArgumentCaptor<DespesaPlanejada> salvas = ArgumentCaptor.forClass(DespesaPlanejada.class);
        verify(repositorio, times(2)).salvar(salvas.capture());
        assertThat(salvas.getAllValues().get(0).getTransacaoId()).isEqualTo(TRANSACAO);
        DespesaPlanejada proxima = salvas.getAllValues().get(1);
        assertThat(proxima.getPrazo()).isEqualTo(HOJE.plusWeeks(1));
        assertThat(proxima.getAnteriorId()).isEqualTo(DESPESA);
    }

    /** Pagamento desfeito e refeito: a sucessora gerada da primeira vez continua valendo. */
    @Test
    void naoGeraUmaSegundaProxima() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(new BigDecimal("600.00"))
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .recorrencia(Recorrencia.SEMANAL)
            .criar()));
        when(repositorio.temSucessora(DESPESA)).thenReturn(true);

        servico.pagar(USUARIO, DESPESA, "Aluguel do carro", new BigDecimal("600.00"), HOJE, CATEGORIA, CONTA);

        verify(repositorio, times(1)).salvar(any());
    }

    @Test
    void pagarAAvulsaNaoGeraProxima() {
        servico.pagar(USUARIO, DESPESA, "Aluguel", new BigDecimal("1500.00"), HOJE, CATEGORIA, CONTA);

        verify(repositorio, times(1)).salvar(any());
        verify(repositorio, never()).temSucessora(anyLong());
    }

    /** Com a próxima já paga, nada é tocado: nem a transação, nem a despesa. */
    @Test
    void naoDesfazSeAProximaJaFoiPaga() {
        DespesaPlanejada paga = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(BigDecimal.TEN)
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .transacaoId(TRANSACAO)
            .recorrencia(Recorrencia.SEMANAL)
            .criar();
        when(repositorio.buscarPagaPorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(paga));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(paga.proxima().pagaCom(100L)));

        assertThatThrownBy(() -> servico.desfazerPagamento(USUARIO, DESPESA))
            .isInstanceOf(PagamentoNaoDesfeitoException.class);
        verify(registroDePagamento, never()).desfazer(any(), any());
        verify(repositorio, never()).salvar(any());
    }

    /** A despesa perde o pagamento antes de a transação sumir, para a cópia em memória não a restaurar. */
    @Test
    void desfazerGravaADespesaSemPagamentoAntesDeExcluirATransacao() {
        DespesaPlanejada paga = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("IPVA")
            .valor(BigDecimal.TEN)
            .prazo(HOJE)
            .usuarioId(USUARIO)
            .transacaoId(TRANSACAO)
            .criar();
        when(repositorio.buscarPagaPorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(paga));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.empty());

        assertThat(servico.desfazerPagamento(USUARIO, DESPESA)).isEqualTo(DesfechoDaProxima.NENHUMA);

        InOrder ordem = inOrder(repositorio, registroDePagamento);
        ordem.verify(repositorio).salvar(argThat(despesa -> !despesa.estaPaga()));
        ordem.verify(registroDePagamento).desfazer(USUARIO, TRANSACAO);
    }

    /** Duas semanas de atraso: entram as que também já venceram e as dos próximos 30 dias, e nenhuma depois. */
    @Test
    void aAtrasadaQueSeRepetePoeAsSeguintesNoPlano() {
        DespesaPlanejada atrasada = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(new BigDecimal("600.00"))
            .prazo(HOJE.minusDays(15))
            .usuarioId(USUARIO)
            .recorrencia(Recorrencia.SEMANAL)
            .criar();
        when(repositorio.travarQueSeRepetemAte(USUARIO, HOJE.plusDays(30))).thenReturn(List.of(atrasada));
        salvarDandoId();

        servico.colocarSeriesEmDia(USUARIO);

        ArgumentCaptor<DespesaPlanejada> salvas = ArgumentCaptor.forClass(DespesaPlanejada.class);
        verify(repositorio, times(6)).salvar(salvas.capture());
        assertThat(salvas.getAllValues()).extracting(DespesaPlanejada::getPrazo)
            .containsExactly(HOJE.minusDays(8), HOJE.minusDays(1), HOJE.plusDays(6), HOJE.plusDays(13), HOJE.plusDays(20), HOJE.plusDays(27));
        assertThat(salvas.getAllValues().get(0).getAnteriorId()).isEqualTo(DESPESA);
    }

    /** A mensal deste mês não traz a do mês que vem antes de ela entrar nos 30 dias. */
    @Test
    void aSeguinteForaDosTrintaDiasNaoEntraAinda() {
        DespesaPlanejada luz = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Luz")
            .valor(BigDecimal.TEN)
            .prazo(HOJE.plusDays(5))
            .usuarioId(USUARIO)
            .recorrencia(Recorrencia.MENSAL)
            .diaDoVencimento(3)
            .criar();
        when(repositorio.travarQueSeRepetemAte(USUARIO, HOJE.plusDays(30))).thenReturn(List.of(luz));

        servico.colocarSeriesEmDia(USUARIO);

        verify(repositorio, never()).salvar(any());
    }

    /** A que já tem a seguinte — paga antes e desfeita, ou posta em dia noutra leitura — não gera outra. */
    @Test
    void aAtrasadaComAProximaNaoGeraOutra() {
        DespesaPlanejada atrasada = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Luz")
            .valor(BigDecimal.TEN)
            .prazo(HOJE.minusDays(3))
            .usuarioId(USUARIO)
            .recorrencia(Recorrencia.MENSAL)
            .diaDoVencimento(25)
            .criar();
        when(repositorio.travarQueSeRepetemAte(USUARIO, HOJE.plusDays(30))).thenReturn(List.of(atrasada));
        when(repositorio.temSucessora(DESPESA)).thenReturn(true);

        servico.colocarSeriesEmDia(USUARIO);

        verify(repositorio, never()).salvar(any());
    }

    /** Só esta: a seguinte passa a vir da anterior, e a anterior não regera a excluída. */
    @Test
    void excluirSoEstaLigaASeguinteAAnterior() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(semanal(DESPESA, 0, 4L, null)));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(semanal(6L, 7, DESPESA, null)));

        servico.excluir(USUARIO, DESPESA, false);

        InOrder ordem = inOrder(repositorio);
        ordem.verify(repositorio).excluir(DESPESA);
        ordem.verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(6L) && despesa.getAnteriorId().equals(4L)));
    }

    /** Só a última: a série continua, e a seguinte entra no plano no lugar dela. */
    @Test
    void excluirSoAUltimaPoeASeguinteNoPlano() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(semanal(DESPESA, 0, 4L, null)));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.empty());

        servico.excluir(USUARIO, DESPESA, false);

        verify(repositorio).excluir(DESPESA);
        verify(repositorio).salvar(argThat(despesa ->
            despesa.getId() == null && despesa.getPrazo().equals(HOJE.plusWeeks(1)) && despesa.getAnteriorId().equals(4L)));
    }

    /** A série inteira: saem as pendentes dos dois lados; a paga fica no histórico. */
    @Test
    void excluirASerieTiraAsPendentesEDeixaAsPagas() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(semanal(DESPESA, 0, 4L, null)));
        when(repositorio.buscarPendentePorIdEUsuario(4L, USUARIO)).thenReturn(Optional.of(semanal(4L, -7, 3L, null)));
        when(repositorio.buscarPendentePorIdEUsuario(3L, USUARIO)).thenReturn(Optional.empty());
        when(repositorio.buscarPagaPorIdEUsuario(3L, USUARIO)).thenReturn(Optional.of(semanal(3L, -14, null, TRANSACAO)));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(semanal(6L, 7, DESPESA, null)));
        when(repositorio.buscarSucessora(6L)).thenReturn(Optional.empty());

        servico.excluir(USUARIO, DESPESA, true);

        verify(repositorio).excluir(DESPESA);
        verify(repositorio).excluir(4L);
        verify(repositorio).excluir(6L);
        verify(repositorio, never()).excluir(3L);
        verify(repositorio, never()).salvar(any());
    }

    /** A que já não se repete é o fim da série: a anterior pendente deixa de se repetir. */
    @Test
    void excluirOFimDaSerieTiraARecorrenciaDaAnterior() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(BigDecimal.TEN)
            .prazo(HOJE.plusDays(5))
            .usuarioId(USUARIO)
            .anteriorId(4L)
            .criar()));
        when(repositorio.buscarPendentePorIdEUsuario(4L, USUARIO)).thenReturn(Optional.of(semanal(4L, -2, null, null)));

        servico.excluir(USUARIO, DESPESA, false);

        verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(4L) && !despesa.seRepete()));
        verify(repositorio).excluir(DESPESA);
    }

    /** A série inteira: o reajuste chega às outras pendentes, e a paga fica como foi. */
    @Test
    void editarASerieLevaAMudancaAsOutrasPendentes() {
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(semanal(DESPESA, 0, 4L, null)));
        when(repositorio.buscarPendentePorIdEUsuario(4L, USUARIO)).thenReturn(Optional.empty());
        when(repositorio.buscarPagaPorIdEUsuario(4L, USUARIO)).thenReturn(Optional.of(semanal(4L, -7, null, TRANSACAO)));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(semanal(6L, 7, DESPESA, null)));
        when(repositorio.buscarSucessora(6L)).thenReturn(Optional.empty());

        servico.atualizar(USUARIO, DESPESA, "Aluguel do carro", new BigDecimal("650.00"), HOJE, Recorrencia.SEMANAL, true);

        verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(6L) && despesa.getValor().compareTo(new BigDecimal("650.00")) == 0));
        verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(DESPESA)));
        verify(repositorio, never()).salvar(argThat(despesa -> despesa.getId().equals(4L)));
    }

    /** As etiquetas postas na série inteira chegam às outras pendentes; tiradas, saem de todas. */
    @Test
    void editarASerieLevaAsEtiquetasAsOutrasPendentes() {
        when(etiquetas.buscarPorIdEUsuario(4L, USUARIO)).thenReturn(Optional.of(new Etiqueta(4L, "Viagem", CorDaEtiqueta.AZUL)));
        when(repositorio.buscarPendentePorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(semanal(DESPESA, 0, null, null)));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(semanal(6L, 7, DESPESA, null)));
        when(repositorio.buscarSucessora(6L)).thenReturn(Optional.empty());

        servico.atualizar(
            USUARIO, DESPESA, "Aluguel do carro", BigDecimal.TEN, HOJE, Recorrencia.SEMANAL, null, null, List.of(4L, ETIQUETA), true
        );

        verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(6L) && despesa.getEtiquetaIds().equals(List.of(ETIQUETA, 4L))));
        verify(repositorio).salvar(argThat(despesa -> despesa.getId().equals(DESPESA) && despesa.getEtiquetaIds().equals(List.of(ETIQUETA, 4L))));
    }

    /** A próxima vence nos 30 dias do plano: fica, porque a desfeita a teria de qualquer jeito. */
    @Test
    void desfazerDaAtrasadaMantemAProxima() {
        DespesaPlanejada paga = DespesaPlanejada.reconstituida()
            .id(DESPESA)
            .descricao("Aluguel do carro")
            .valor(BigDecimal.TEN)
            .prazo(HOJE.minusDays(1))
            .usuarioId(USUARIO)
            .transacaoId(TRANSACAO)
            .recorrencia(Recorrencia.SEMANAL)
            .criar();
        when(repositorio.buscarPagaPorIdEUsuario(DESPESA, USUARIO)).thenReturn(Optional.of(paga));
        when(repositorio.buscarSucessora(DESPESA)).thenReturn(Optional.of(paga.semPagamento().proxima()));

        assertThat(servico.desfazerPagamento(USUARIO, DESPESA)).isEqualTo(DesfechoDaProxima.MANTIDA_NO_PERIODO);
        verify(repositorio, never()).excluir(anyLong());
    }

    @Test
    void excluiADoProprioUsuario() {
        servico.excluir(USUARIO, DESPESA, false);

        verify(repositorio).excluir(DESPESA);
    }

    /** Uma ocorrência do aluguel semanal, {@code dias} depois de hoje. */
    private static DespesaPlanejada semanal(Long id, int dias, Long anteriorId, Long transacaoId) {
        return DespesaPlanejada.reconstituida()
            .id(id)
            .descricao("Aluguel do carro")
            .valor(BigDecimal.TEN)
            .prazo(HOJE.plusDays(dias))
            .usuarioId(USUARIO)
            .transacaoId(transacaoId)
            .recorrencia(Recorrencia.SEMANAL)
            .anteriorId(anteriorId)
            .criar();
    }

    /** O que o banco faria: grava e devolve com id. */
    private void salvarDandoId() {
        AtomicLong proximoId = new AtomicLong(100);
        when(repositorio.salvar(any())).thenAnswer(chamada -> {
            DespesaPlanejada despesa = chamada.getArgument(0);
            return DespesaPlanejada.reconstituida()
                .id(proximoId.getAndIncrement())
                .descricao(despesa.getDescricao())
                .valor(despesa.getValor())
                .prazo(despesa.getPrazo())
                .usuarioId(despesa.getUsuarioId())
                .transacaoId(despesa.getTransacaoId())
                .recorrencia(despesa.getRecorrencia())
                .diaDoVencimento(despesa.getDiaDoVencimento())
                .anteriorId(despesa.getAnteriorId())
                .parcelamento(despesa.getParcelamento())
                .etiquetas(despesa.getEtiquetas())
                .criar();
        });
    }
}
