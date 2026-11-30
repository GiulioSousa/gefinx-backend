package com.gefinx.backend.planejamento.aplicacao;

import com.gefinx.backend.planejamento.dominio.CategoriaDoPlanejamento;
import com.gefinx.backend.planejamento.dominio.DizimoDoMes;
import com.gefinx.backend.planejamento.dominio.FonteDeSaldo;
import com.gefinx.backend.planejamento.dominio.Lancamento;
import com.gefinx.backend.planejamento.dominio.PagamentoLancado;
import com.gefinx.backend.planejamento.dominio.RegistroDePagamento;
import com.gefinx.backend.planejamento.dominio.RepositorioDizimo;
import com.gefinx.backend.planejamento.dominio.excecoes.RecursoNaoEncontradoNoPlanejamentoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * O dízimo de cada mês, desde o início escolhido: {@link DizimoDoMes#PERCENTUAL} das receitas,
 * menos as despesas das categorias que descontam.
 *
 * <p><b>Todas as contas entram</b>, inclusive as de fora do planejamento: o dízimo é sobre a
 * renda, e não sobre o dinheiro que o plano usa para pagar. Pelo mesmo motivo as despesas
 * descontadas também vêm de todas.
 *
 * <p><b>Ficam fora</b> a receita de abertura de conta, o "Saldo inicial", que é dinheiro que já
 * se tinha; os lançamentos com data depois de hoje, como o saldo do planejamento faz com a
 * receita agendada; e as próprias frações pagas, que de outro modo baixariam o dízimo se a
 * categoria delas fosse uma das que descontam.
 */
@Service
public class DizimoService {

    private final RepositorioDizimo repositorio;
    private final FonteDeSaldo fonteDeSaldo;
    private final RegistroDePagamento registroDePagamento;
    private final Clock relogio;

    public DizimoService(
        RepositorioDizimo repositorio,
        FonteDeSaldo fonteDeSaldo,
        RegistroDePagamento registroDePagamento,
        Clock relogio
    ) {
        this.repositorio = repositorio;
        this.fonteDeSaldo = fonteDeSaldo;
        this.registroDePagamento = registroDePagamento;
        this.relogio = relogio;
    }

    public Optional<YearMonth> inicio(Long usuarioId) {
        return repositorio.inicio(usuarioId);
    }

    /**
     * Um dízimo por mês, do início até o mês de hoje. Vazio quando o dízimo não está ativo, ou
     * quando o início ainda não chegou.
     */
    public List<DizimoDoMes> meses(Long usuarioId) {
        Optional<YearMonth> inicio = repositorio.inicio(usuarioId);
        LocalDate hoje = LocalDate.now(relogio);
        if (inicio.isEmpty() || inicio.get().isAfter(YearMonth.from(hoje))) {
            return List.of();
        }
        LocalDate desde = inicio.get().atDay(1);

        Map<Long, YearMonth> mesPorPagamento = repositorio.pagamentos(usuarioId);
        Optional<Long> abertura = fonteDeSaldo.categoriaDeAbertura(usuarioId);
        Set<Long> deduzidas = repositorio.categoriasDeduzidas(usuarioId);

        List<Lancamento> receitas = fonteDeSaldo.receitasLancadas(usuarioId, desde, hoje).stream()
            .filter(receita -> abertura.map(id -> !id.equals(receita.categoriaId())).orElse(true))
            .toList();
        List<Lancamento> deducoes = deduzidas.isEmpty() ? List.of() : fonteDeSaldo
            .despesasLancadas(usuarioId, desde, hoje).stream()
            .filter(despesa -> deduzidas.contains(despesa.categoriaId()))
            .filter(despesa -> !mesPorPagamento.containsKey(despesa.transacaoId()))
            .toList();

        Map<YearMonth, List<PagamentoLancado>> pagamentosPorMes = mesPorPagamento.isEmpty()
            ? Map.of()
            : fonteDeSaldo.pagamentos(usuarioId, mesPorPagamento.keySet()).stream()
                .collect(Collectors.groupingBy(pagamento -> mesPorPagamento.get(pagamento.transacaoId())));

        return DizimoDoMes.calcularMeses(inicio.get(), hoje, receitas, deducoes, pagamentosPorMes);
    }

    /** Os ids, entre os informados, que são frações do dízimo — o custo diário os deixa de fora. */
    public Set<Long> filtrarPagamentos(Long usuarioId, List<Long> transacaoIds) {
        return repositorio.filtrarPagamentos(usuarioId, transacaoIds);
    }

    public Set<Long> categoriasDeduzidas(Long usuarioId) {
        return repositorio.categoriasDeduzidas(usuarioId);
    }

    /**
     * A configuração inteira de uma vez, como a tela a manda: o início, nulo para desativar, e as
     * categorias que descontam. Só categoria de despesa do usuário; a de receita é recusada como
     * a alheia, com {@code 404}, a mesma regra das categorias do custo diário.
     */
    @Transactional
    public void configurar(Long usuarioId, YearMonth inicio, Set<Long> categoriasDeduzidas) {
        Set<Long> categoriasDeDespesa = fonteDeSaldo.listarCategoriasDeDespesa(usuarioId).stream()
            .map(CategoriaDoPlanejamento::id)
            .collect(Collectors.toSet());
        if (!categoriasDeDespesa.containsAll(categoriasDeduzidas)) {
            throw new RecursoNaoEncontradoNoPlanejamentoException("Categoria não encontrada");
        }
        repositorio.definirInicio(usuarioId, inicio);
        repositorio.substituirCategoriasDeduzidas(usuarioId, categoriasDeduzidas);
    }

    /**
     * Lança a fração em finanças e a liga ao mês, numa transação de banco só — pela mesma razão
     * do pagamento de uma despesa planejada: em duas chamadas, uma falha no meio deixaria o valor
     * fora do saldo e ainda no dízimo.
     *
     * <p>Só um mês que já começou, desde o início do dízimo: o de um mês futuro ainda não tem
     * valor. Pagar mais do que o restante é aceito — a sobra fica como oferta.
     *
     * @return o id da transação criada
     */
    @Transactional
    public Long pagar(
        Long usuarioId,
        YearMonth mes,
        String descricao,
        BigDecimal valor,
        LocalDate data,
        Long categoriaId,
        Long contaId
    ) {
        YearMonth inicio = repositorio.inicio(usuarioId).orElse(null);
        if (inicio == null || mes.isBefore(inicio) || mes.isAfter(YearMonth.now(relogio))) {
            throw new RecursoNaoEncontradoNoPlanejamentoException("Dízimo do mês não encontrado");
        }
        Long transacaoId = registroDePagamento.registrar(usuarioId, descricao, valor, data, categoriaId, contaId);
        repositorio.registrarPagamento(usuarioId, transacaoId, mes);
        return transacaoId;
    }

    /**
     * Exclui a transação da fração, e o {@code CASCADE} leva a ligação junto. Uma transação que
     * não é fração do dízimo do usuário dá {@code 404}: este caminho não exclui outra coisa.
     */
    @Transactional
    public void desfazerPagamento(Long usuarioId, Long transacaoId) {
        if (repositorio.filtrarPagamentos(usuarioId, List.of(transacaoId)).isEmpty()) {
            throw new RecursoNaoEncontradoNoPlanejamentoException("Fração do dízimo não encontrada");
        }
        registroDePagamento.desfazer(usuarioId, transacaoId);
    }
}
