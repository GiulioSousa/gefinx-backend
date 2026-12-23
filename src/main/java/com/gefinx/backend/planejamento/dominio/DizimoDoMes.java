package com.gefinx.backend.planejamento.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * O dízimo de um mês: {@link #PERCENTUAL} das receitas, menos as despesas das categorias que
 * descontam, com vencimento no último dia do próprio mês.
 *
 * <p><b>Calculado, e não guardado.</b> O valor muda a cada lançamento do mês, e um mês quitado
 * reabre se uma receita for lançada nele depois. Uma linha de despesa planejada teria de ser
 * reescrita a cada leitura, e a regra "paga é a que tem transação" não serve para frações.
 *
 * <p><b>Pago em frações.</b> Cada uma é uma transação de despesa, e o {@code restante} é o
 * {@code devido} mais o {@code anterior}, menos a soma delas. O que passar disso fica como
 * oferta: o restante não fica negativo, e não abate o mês seguinte.
 *
 * <p><b>O que não foi pago passa para o mês seguinte.</b> Quando um mês acaba com restante, ele
 * vai inteiro como {@code anterior} do mês seguinte, e o mês que acabou fica com {@code levado}
 * no lugar do restante. Assim o plano tem um dízimo só, o do mês de hoje, com tudo o que se
 * deve. Uma receita lançada depois num mês passado chega ao mês de hoje pelo mesmo caminho.
 *
 * <p><b>Base negativa é zero</b>, sem levar a diferença para o mês seguinte: um mês com mais
 * despesas descontadas do que receitas não tem dízimo, e não cria crédito.
 *
 * <p>No {@link PlanoDePagamento}, o dízimo é o primeiro a ser coberto pelo saldo, com o
 * {@code restante} como valor, e não tem meta própria.
 */
public record DizimoDoMes(
    YearMonth mes,
    BigDecimal receitas,
    BigDecimal deducoes,
    BigDecimal base,
    BigDecimal devido,
    BigDecimal anterior,
    BigDecimal pago,
    BigDecimal restante,
    BigDecimal levado,
    List<PagamentoLancado> pagamentos
) implements CompromissoDoPlano {

    /** Dez por cento, por definição. */
    public static final BigDecimal PERCENTUAL = new BigDecimal("0.10");

    private static final Locale PORTUGUES = Locale.forLanguageTag("pt-BR");

    public DizimoDoMes {
        Objects.requireNonNull(mes);
        pagamentos = List.copyOf(pagamentos);
    }

    /** Um mês sem nada vindo do anterior. */
    public static DizimoDoMes calcular(
        YearMonth mes,
        BigDecimal receitas,
        BigDecimal deducoes,
        List<PagamentoLancado> pagamentos
    ) {
        return calcular(mes, receitas, deducoes, BigDecimal.ZERO, pagamentos);
    }

    /**
     * Arredondado no centavo, pela regra comum: o dízimo é uma parte da renda, e não uma meta a
     * alcançar, que pediria o arredondamento para cima.
     *
     * @param anterior o que o mês anterior deixou de pagar
     */
    public static DizimoDoMes calcular(
        YearMonth mes,
        BigDecimal receitas,
        BigDecimal deducoes,
        BigDecimal anterior,
        List<PagamentoLancado> pagamentos
    ) {
        BigDecimal base = receitas.subtract(deducoes).max(BigDecimal.ZERO);
        BigDecimal devido = base.multiply(PERCENTUAL).setScale(2, RoundingMode.HALF_UP);
        BigDecimal pago = pagamentos.stream()
            .map(PagamentoLancado::valor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal restante = devido.add(anterior).subtract(pago).max(BigDecimal.ZERO);
        return new DizimoDoMes(
            mes, receitas, deducoes, base, devido, anterior, pago, restante, BigDecimal.ZERO, pagamentos);
    }

    /**
     * Um dízimo para cada mês de {@code inicio} até o mês de {@code hoje}, inclusive, cada um
     * levando o seu restante para o seguinte. Só o mês de hoje fica com restante. Os
     * lançamentos já chegam filtrados — sem a abertura de conta, só as categorias que
     * descontam, sem as frações pagas — e são separados aqui pelo mês da data.
     *
     * @param pagamentos as frações de cada mês; mês sem fração pode faltar
     */
    public static List<DizimoDoMes> calcularMeses(
        YearMonth inicio,
        LocalDate hoje,
        List<Lancamento> receitas,
        List<Lancamento> deducoes,
        Map<YearMonth, List<PagamentoLancado>> pagamentos
    ) {
        YearMonth mesDeHoje = YearMonth.from(hoje);
        List<DizimoDoMes> meses = new ArrayList<>();
        BigDecimal anterior = BigDecimal.ZERO;
        for (YearMonth mes = inicio; !mes.isAfter(mesDeHoje); mes = mes.plusMonths(1)) {
            DizimoDoMes dizimo = calcular(
                mes,
                somarNoMes(receitas, mes),
                somarNoMes(deducoes, mes),
                anterior,
                pagamentos.getOrDefault(mes, List.of())
            );
            if (mes.isBefore(mesDeHoje)) {
                dizimo = dizimo.levarAdiante();
            }
            anterior = dizimo.levado();
            meses.add(dizimo);
        }
        return meses;
    }

    /** O mês fechado: o restante passa para o seguinte, e aqui não fica nada a pagar. */
    private DizimoDoMes levarAdiante() {
        return new DizimoDoMes(
            mes, receitas, deducoes, base, devido, anterior, pago, BigDecimal.ZERO, restante, pagamentos);
    }

    private static BigDecimal somarNoMes(List<Lancamento> lancamentos, YearMonth mes) {
        return lancamentos.stream()
            .filter(lancamento -> YearMonth.from(lancamento.data()).equals(mes))
            .map(Lancamento::valor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** O mesmo mês com mais {@code valor} de receita: quanto ele passaria a dever. */
    public DizimoDoMes comMaisReceita(BigDecimal valor) {
        return calcular(mes, receitas.add(valor), deducoes, anterior, pagamentos);
    }

    /** O que se pagou acima do devido somado ao anterior. Não abate o mês seguinte. */
    public BigDecimal oferta() {
        return pago.subtract(devido).subtract(anterior).max(BigDecimal.ZERO);
    }

    public boolean quitado() {
        return restante.signum() == 0;
    }

    @Override
    public Long getId() {
        return null;
    }

    /** "Dízimo de dezembro/2026": o ano vai junto porque o mês anterior pode ser de outro ano. */
    @Override
    public String getDescricao() {
        return "Dízimo de " + mes.getMonth().getDisplayName(TextStyle.FULL, PORTUGUES) + "/" + mes.getYear();
    }

    @Override
    public BigDecimal getValor() {
        return restante;
    }

    @Override
    public LocalDate getPrazo() {
        return mes.atEndOfMonth();
    }
}
