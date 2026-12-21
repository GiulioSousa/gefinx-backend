package com.gefinx.backend.financas.aplicacao;

import com.gefinx.backend.financas.dominio.Categoria;
import com.gefinx.backend.financas.dominio.MovimentoDoMes;
import com.gefinx.backend.financas.dominio.Periodo;
import com.gefinx.backend.financas.dominio.RepositorioCategoria;
import com.gefinx.backend.financas.dominio.RepositorioTransacao;
import com.gefinx.backend.financas.dominio.TipoTransacao;
import com.gefinx.backend.financas.dominio.TotalPorCategoria;
import com.gefinx.backend.financas.dominio.excecoes.RelatorioInvalidoException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * O relatório mensal: o movimento de cada mês e o saldo com que ele terminou, e onde o dinheiro
 * de um mês foi, por categoria. Só leitura — as somas são as mesmas do saldo, agrupadas.
 *
 * <p><b>A receita de abertura de conta fica fora das receitas</b> ({@link ContaService#CATEGORIA_ABERTURA}),
 * como fica fora do dízimo: é dinheiro que já se tinha, e não renda do mês. Contada, ela inflava
 * as receitas, o resultado e a parte que sobrou do mês em que as contas foram criadas, e o fazia
 * parecer o melhor mês. <b>No saldo ela continua</b>: o dinheiro existe, e o saldo no fim de cada
 * mês tem de ser o mesmo do Painel. Por isso, no mês da abertura, o saldo sobe mais do que o
 * resultado.
 */
@Service
public class RelatorioService {

    /** Dois anos: o bastante para comparar o mesmo mês de um ano com o do anterior. */
    static final int MAXIMO_DE_MESES = 24;

    /** Quantos meses antes do escolhido entram na média de cada categoria. */
    static final int MESES_DA_MEDIA = 3;

    private final RepositorioTransacao repositorioTransacao;
    private final RepositorioCategoria repositorioCategoria;
    private final CalcularSaldoService calcularSaldoService;

    public RelatorioService(
        RepositorioTransacao repositorioTransacao,
        RepositorioCategoria repositorioCategoria,
        CalcularSaldoService calcularSaldoService
    ) {
        this.repositorioTransacao = repositorioTransacao;
        this.repositorioCategoria = repositorioCategoria;
        this.calcularSaldoService = calcularSaldoService;
    }

    /**
     * Um item por mês de {@code inicio} a {@code fim}, inclusive — também os meses sem lançamento,
     * com zero, para a série não ter buracos que um gráfico desenharia como meses vizinhos.
     *
     * <p>{@code saldoAoFim} parte do saldo consolidado até o fim do mês anterior ao início e soma
     * o resultado de cada mês. É o mesmo número que o Painel mostraria com o período "até o fim
     * daquele mês", sem uma consulta por mês.
     */
    public List<ResumoDoMes> mensal(Long usuarioId, YearMonth inicio, YearMonth fim) {
        if (fim.isBefore(inicio)) {
            throw new RelatorioInvalidoException("O mês final não pode ser anterior ao inicial");
        }
        if (ChronoUnit.MONTHS.between(inicio, fim) + 1 > MAXIMO_DE_MESES) {
            throw new RelatorioInvalidoException("O relatório cobre no máximo " + MAXIMO_DE_MESES + " meses");
        }

        BigDecimal saldo = calcularSaldoService
            .calcular(usuarioId, new Periodo(null, inicio.atDay(1).minusDays(1)))
            .saldo();
        Periodo periodo = new Periodo(inicio.atDay(1), fim.atEndOfMonth());
        Map<YearMonth, MovimentoDoMes> porMes = repositorioTransacao.somarPorMes(usuarioId, periodo).stream()
            .collect(Collectors.toMap(MovimentoDoMes::mes, Function.identity()));
        Map<YearMonth, BigDecimal> aberturas = aberturasPorMes(usuarioId, periodo);

        List<ResumoDoMes> meses = new ArrayList<>();
        for (YearMonth mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            MovimentoDoMes movimento = porMes.getOrDefault(mes, MovimentoDoMes.vazio(mes));
            BigDecimal abertura = aberturas.getOrDefault(mes, BigDecimal.ZERO);
            BigDecimal receitas = movimento.receitas().subtract(abertura);
            BigDecimal resultado = receitas.subtract(movimento.despesas());
            saldo = saldo.add(resultado).add(abertura);
            meses.add(new ResumoDoMes(mes, receitas, movimento.despesas(), resultado, saldo));
        }
        return meses;
    }

    /**
     * Do maior total para o menor: a pergunta é para onde foi a maior parte.
     *
     * <p>Cada categoria vem com a média dela nos {@link #MESES_DA_MEDIA} meses anteriores ao
     * escolhido, para dizer se o mês fugiu do costume. <b>A média divide pelos meses em que houve
     * movimento</b> — qualquer receita ou despesa —, e não sempre por três: quem começou a usar o
     * sistema há um mês teria a média diluída por meses em que nada foi lançado. Um mês com
     * movimento e sem gasto na categoria conta como zero, porque nele o costume foi não gastar.
     * Sem nenhum mês com movimento, a média é nula.
     *
     * <p>A categoria da abertura de conta não aparece nas receitas, pela razão do topo da classe.
     */
    public List<TotalDaCategoria> porCategoria(Long usuarioId, YearMonth mes, TipoTransacao tipo) {
        if (tipo == TipoTransacao.TRANSFERENCIA) {
            throw new RelatorioInvalidoException("Transferência não tem categoria");
        }
        Map<Long, String> nomes = repositorioCategoria.listarPorUsuario(usuarioId).stream()
            .collect(Collectors.toMap(Categoria::getId, Categoria::getNome));

        Periodo anteriores = new Periodo(
            mes.minusMonths(MESES_DA_MEDIA).atDay(1), mes.minusMonths(1).atEndOfMonth());
        // Um mês em que só houve a abertura de conta não conta: nele o uso ainda não tinha começado.
        Map<YearMonth, BigDecimal> aberturasAnteriores = aberturasPorMes(usuarioId, anteriores);
        int mesesNaMedia = (int) repositorioTransacao.somarPorMes(usuarioId, anteriores).stream()
            .filter(movimento -> movimento.despesas().signum() > 0 || movimento.receitas()
                .subtract(aberturasAnteriores.getOrDefault(movimento.mes(), BigDecimal.ZERO)).signum() > 0)
            .count();
        Optional<Long> abertura = categoriaDeAbertura(usuarioId);
        Map<Long, BigDecimal> somaAnterior = mesesNaMedia == 0 ? Map.of() : repositorioTransacao
            .somarPorCategoria(usuarioId, tipo, anteriores).stream()
            .collect(Collectors.toMap(TotalPorCategoria::categoriaId, TotalPorCategoria::total));

        return repositorioTransacao
            .somarPorCategoria(usuarioId, tipo, new Periodo(mes.atDay(1), mes.atEndOfMonth())).stream()
            .filter(total -> abertura.map(id -> !id.equals(total.categoriaId())).orElse(true))
            .map(total -> new TotalDaCategoria(
                total.categoriaId(),
                nomes.get(total.categoriaId()),
                total.total(),
                mesesNaMedia == 0 ? null : somaAnterior.getOrDefault(total.categoriaId(), BigDecimal.ZERO)
                    .divide(BigDecimal.valueOf(mesesNaMedia), 2, RoundingMode.HALF_UP),
                mesesNaMedia
            ))
            .sorted(Comparator.comparing(TotalDaCategoria::total).reversed())
            .toList();
    }

    private Optional<Long> categoriaDeAbertura(Long usuarioId) {
        return repositorioCategoria
            .buscarPorNomeTipoUsuario(ContaService.CATEGORIA_ABERTURA, TipoTransacao.RECEITA, usuarioId)
            .map(Categoria::getId);
    }

    /** Vazio quando o usuário nunca abriu conta com saldo: a categoria só nasce no primeiro uso. */
    private Map<YearMonth, BigDecimal> aberturasPorMes(Long usuarioId, Periodo periodo) {
        return categoriaDeAbertura(usuarioId)
            .map(id -> repositorioTransacao.somarReceitasPorMesNaCategoria(usuarioId, id, periodo))
            .orElse(Map.of());
    }

    public record ResumoDoMes(
        YearMonth mes,
        BigDecimal receitas,
        BigDecimal despesas,
        BigDecimal resultado,
        BigDecimal saldoAoFim
    ) {
    }

    /** {@code mediaAnterior} é nula quando {@code mesesNaMedia} é zero. */
    public record TotalDaCategoria(
        Long categoriaId,
        String nome,
        BigDecimal total,
        BigDecimal mediaAnterior,
        int mesesNaMedia
    ) {
    }
}
