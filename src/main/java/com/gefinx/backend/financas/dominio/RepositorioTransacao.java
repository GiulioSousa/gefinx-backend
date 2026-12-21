package com.gefinx.backend.financas.dominio;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface RepositorioTransacao {

    Transacao salvar(Transacao transacao);

    /**
     * Uma fatia do histórico do usuário, do lançamento mais recente para o mais antigo.
     *
     * <p>Devolve {@link Pagina} e não {@code List} porque o histórico só cresce: uma
     * listagem sem teto carrega tudo que já foi lançado para exibir a primeira tela.
     */
    Pagina<Transacao> listarPorUsuario(Long usuarioId, FiltroDeTransacoes filtro, int pagina, int tamanho);

    Optional<Transacao> buscarPorIdEUsuario(Long id, Long usuarioId);

    /** As do usuário entre as informadas; id de outro dono, ou inexistente, fica de fora. */
    List<Transacao> listarPorIdsEUsuario(Collection<Long> ids, Long usuarioId);

    void excluir(Long id);

    boolean existePorCategoria(Long categoriaId);

    /** Conta origem ou destino: as duas pontas prendem a conta contra exclusão. */
    boolean existePorConta(Long contaId);

    /*
     * As somas do saldo recebem o período e o dono mesmo quando a conta já foi conferida: são
     * o mesmo recorte da listagem, montado pelos mesmos predicados, de modo que o total de um
     * período e a lista desse período não têm como discordar sobre quais linhas entram.
     */

    BigDecimal somarValorPorUsuarioETipo(Long usuarioId, TipoTransacao tipo, Periodo periodo);

    BigDecimal somarValorPorContaETipo(Long usuarioId, Long contaId, TipoTransacao tipo, Periodo periodo);

    /** Assinado: o que entrou na conta por transferência menos o que saiu dela. */
    BigDecimal somarTransferenciasLiquidasDaConta(Long usuarioId, Long contaId, Periodo periodo);

    /**
     * Receitas e despesas de cada mês do período, numa consulta só. Mês sem lançamento não vem:
     * quem monta a série é que preenche o buraco com zero.
     */
    List<MovimentoDoMes> somarPorMes(Long usuarioId, Periodo periodo);

    /** As receitas de uma categoria, mês a mês. Mês sem lançamento nela não vem. */
    Map<YearMonth, BigDecimal> somarReceitasPorMesNaCategoria(Long usuarioId, Long categoriaId, Periodo periodo);

    /** O total de cada categoria do tipo, no período. Categoria sem lançamento não vem. */
    List<TotalPorCategoria> somarPorCategoria(Long usuarioId, TipoTransacao tipo, Periodo periodo);

    /** Saldo de cada conta do usuário numa consulta só, em vez de uma por conta. */
    List<SaldoDaConta> resumirSaldoPorConta(Long usuarioId);

    /**
     * O primeiro dia em que o saldo da conta, acumulado desde o começo, fica abaixo de zero —
     * ou vazio, se isso não acontece em dia algum. Conta o que ainda não foi enviado ao banco
     * na transação corrente: é chamado logo depois de gravar, para conferir o efeito.
     */
    Optional<SaldoNoDia> primeiroDiaNegativo(Long contaId);
}
