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
 * {@code devido} menos a soma delas. O que passar do devido fica como oferta: o restante não
 * fica negativo, e não abate o mês seguinte.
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
    BigDecimal pago,
    BigDecimal restante,
    List<PagamentoLancado> pagamentos
) implements CompromissoDoPlano {

    /** Dez por cento, por definição. */
    public static final BigDecimal PERCENTUAL = new BigDecimal("0.10");

    private static final Locale PORTUGUES = Locale.forLanguageTag("pt-BR");

    public DizimoDoMes {
        Objects.requireNonNull(mes);
        pagamentos = List.copyOf(pagamentos);
    }

    /**
     * Arredondado no centavo, pela regra comum: o dízimo é uma parte da renda, e não uma meta a
     * alcançar, que pediria o arredondamento para cima.
     */
    public static DizimoDoMes calcular(
        YearMonth mes,
        BigDecimal receitas,
        BigDecimal deducoes,
        List<PagamentoLancado> pagamentos
    ) {
        BigDecimal base = receitas.subtract(deducoes).max(BigDecimal.ZERO);
        BigDecimal devido = base.multiply(PERCENTUAL).setScale(2, RoundingMode.HALF_UP);
        BigDecimal pago = pagamentos.stream()
            .map(PagamentoLancado::valor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal restante = devido.subtract(pago).max(BigDecimal.ZERO);
        return new DizimoDoMes(mes, receitas, deducoes, base, devido, pago, restante, pagamentos);
    }

    /**
     * Um dízimo para cada mês de {@code inicio} até o mês de {@code hoje}, inclusive. Os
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
        List<DizimoDoMes> meses = new ArrayList<>();
        for (YearMonth mes = inicio; !mes.isAfter(YearMonth.from(hoje)); mes = mes.plusMonths(1)) {
            meses.add(calcular(
                mes,
                somarNoMes(receitas, mes),
                somarNoMes(deducoes, mes),
                pagamentos.getOrDefault(mes, List.of())
            ));
        }
        return meses;
    }

    private static BigDecimal somarNoMes(List<Lancamento> lancamentos, YearMonth mes) {
        return lancamentos.stream()
            .filter(lancamento -> YearMonth.from(lancamento.data()).equals(mes))
            .map(Lancamento::valor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean quitado() {
        return restante.signum() == 0;
    }

    @Override
    public Long getId() {
        return null;
    }

    /** "Dízimo de dezembro/2026": o ano vai junto porque meses atrasados podem se acumular na virada. */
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
