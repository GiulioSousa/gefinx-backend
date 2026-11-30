package com.gefinx.backend.planejamento.infraestrutura;

import com.gefinx.backend.financas.aplicacao.CalcularSaldoService;
import com.gefinx.backend.financas.aplicacao.CategoriaService;
import com.gefinx.backend.financas.aplicacao.ContaService;
import com.gefinx.backend.financas.aplicacao.TransacaoService;
import com.gefinx.backend.financas.dominio.Categoria;
import com.gefinx.backend.financas.dominio.Conta;
import com.gefinx.backend.financas.dominio.FiltroDeTransacoes;
import com.gefinx.backend.financas.dominio.Pagina;
import com.gefinx.backend.financas.dominio.Periodo;
import com.gefinx.backend.financas.dominio.TipoTransacao;
import com.gefinx.backend.financas.dominio.Transacao;
import com.gefinx.backend.planejamento.dominio.CategoriaDoPlanejamento;
import com.gefinx.backend.planejamento.dominio.ContaDoPlanejamento;
import com.gefinx.backend.planejamento.dominio.FonteDeSaldo;
import com.gefinx.backend.planejamento.dominio.Lancamento;
import com.gefinx.backend.planejamento.dominio.PagamentoLancado;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A ponte de leitura com finanças. Ela e {@link RegistroDePagamentoViaFinancas}, a de escrita,
 * são os únicos lugares do planejamento que conhecem classes de lá. Chama os serviços de
 * aplicação, e não os repositórios: o saldo tem regras — transferência fora do consolidado,
 * dentro do saldo por conta — que só os serviços sabem aplicar.
 */
@Component
public class FonteDeSaldoViaFinancas implements FonteDeSaldo {

    /** O teto da listagem de transações. */
    private static final int TAMANHO_DA_PAGINA = 100;

    private final CalcularSaldoService calcularSaldoService;
    private final ContaService contaService;
    private final CategoriaService categoriaService;
    private final TransacaoService transacaoService;

    public FonteDeSaldoViaFinancas(
        CalcularSaldoService calcularSaldoService,
        ContaService contaService,
        CategoriaService categoriaService,
        TransacaoService transacaoService
    ) {
        this.calcularSaldoService = calcularSaldoService;
        this.contaService = contaService;
        this.categoriaService = categoriaService;
        this.transacaoService = transacaoService;
    }

    /**
     * O consolidado menos o saldo de cada conta de fora. A subtração acerta com
     * transferência: o consolidado não a enxerga, e o saldo por conta sim — então dinheiro
     * levado do banco para a carteira sai do planejamento, que é o que se quer de uma conta
     * de fora.
     */
    @Override
    public BigDecimal saldoAte(Long usuarioId, LocalDate dia, Set<Long> contasDeFora) {
        Periodo ateODia = new Periodo(null, dia);
        BigDecimal saldo = calcularSaldoService.calcular(usuarioId, ateODia).saldo();
        for (Long contaId : contasDeFora) {
            saldo = saldo.subtract(calcularSaldoService.calcularPorConta(usuarioId, contaId, ateODia).saldo());
        }
        return saldo;
    }

    @Override
    public List<ContaDoPlanejamento> listarContas(Long usuarioId) {
        return contaService.listar(usuarioId).stream()
            .map(conta -> new ContaDoPlanejamento(conta.getId(), conta.getNome()))
            .toList();
    }

    @Override
    public List<CategoriaDoPlanejamento> listarCategoriasDeDespesa(Long usuarioId) {
        return categoriaService.listar(usuarioId).stream()
            .filter(categoria -> categoria.getTipo() == TipoTransacao.DESPESA)
            .map(categoria -> new CategoriaDoPlanejamento(categoria.getId(), categoria.getNome()))
            .toList();
    }

    @Override
    public List<Lancamento> despesasLancadas(Long usuarioId, LocalDate inicio, LocalDate fim) {
        return lancamentos(usuarioId, TipoTransacao.DESPESA, inicio, fim);
    }

    @Override
    public List<Lancamento> receitasLancadas(Long usuarioId, LocalDate inicio, LocalDate fim) {
        return lancamentos(usuarioId, TipoTransacao.RECEITA, inicio, fim);
    }

    /**
     * Pela mesma listagem paginada da tela de transações, página a página até o fim. Trinta
     * dias de lançamentos de uso pessoal são poucas páginas, e reaproveitar a listagem poupa
     * finanças de ganhar uma consulta só para o planejamento.
     */
    private List<Lancamento> lancamentos(Long usuarioId, TipoTransacao tipo, LocalDate inicio, LocalDate fim) {
        FiltroDeTransacoes doPeriodo = new FiltroDeTransacoes(inicio, fim, tipo, null, null);
        List<Lancamento> lancamentos = new ArrayList<>();
        Pagina<Transacao> pagina;
        int numero = 0;
        do {
            pagina = transacaoService.listar(usuarioId, doPeriodo, numero++, TAMANHO_DA_PAGINA);
            pagina.itens().forEach(transacao -> lancamentos.add(new Lancamento(
                transacao.getId(),
                transacao.getValor(),
                transacao.getDataTransacao(),
                transacao.getContaId(),
                transacao.getCategoriaId()
            )));
        } while (numero < pagina.totalPaginas());
        return lancamentos;
    }

    /**
     * Pelo nome que o próprio finanças dá a ela ao criá-la sob demanda. Aqui comparar pelo nome
     * não é o problema que a regra 4 da Etapa 25 recusou: o nome não é livre, é o de finanças, e
     * renomear a categoria à mão já faria finanças criar outra na abertura seguinte.
     */
    @Override
    public Optional<Long> categoriaDeAbertura(Long usuarioId) {
        return categoriaService.listar(usuarioId).stream()
            .filter(categoria -> categoria.getTipo() == TipoTransacao.RECEITA)
            .filter(categoria -> categoria.getNome().equals(ContaService.CATEGORIA_ABERTURA))
            .map(Categoria::getId)
            .findFirst();
    }

    /** Os nomes saem das listas do usuário, como na listagem de transações: uma consulta por tipo, e não uma por linha. */
    @Override
    public List<PagamentoLancado> pagamentos(Long usuarioId, Collection<Long> transacaoIds) {
        List<Transacao> transacoes = transacaoService.buscarPorIds(usuarioId, transacaoIds);
        if (transacoes.isEmpty()) {
            return List.of();
        }
        Map<Long, String> nomesPorConta = contaService.listar(usuarioId).stream()
            .collect(Collectors.toMap(Conta::getId, Conta::getNome));
        Map<Long, String> nomesPorCategoria = categoriaService.listar(usuarioId).stream()
            .collect(Collectors.toMap(Categoria::getId, Categoria::getNome));
        return transacoes.stream()
            .map(transacao -> new PagamentoLancado(
                transacao.getId(),
                transacao.getValor(),
                transacao.getDataTransacao(),
                nomesPorConta.get(transacao.getContaId()),
                nomesPorCategoria.get(transacao.getCategoriaId())
            ))
            .toList();
    }
}
