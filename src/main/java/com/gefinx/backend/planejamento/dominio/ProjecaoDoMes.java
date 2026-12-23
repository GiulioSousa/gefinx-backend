package com.gefinx.backend.planejamento.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Com quanto o mês de hoje deve terminar, a partir do plano do dia. São duas leituras do mesmo
 * mês: {@code semNovasReceitas}, se nada mais entrar, e {@code comAMeta}, ganhando a meta de hoje
 * em cada dia de trabalho que falta.
 *
 * <p>A conta, parcela por parcela, para quem lê poder refazê-la: o saldo de agora; o
 * {@code agendado}, os lançamentos já feitos com data até o fim do mês; menos as despesas
 * planejadas que vencem até lá, com as atrasadas; menos o restante do dízimo; menos o gasto do dia
 * a dia. A leitura com a meta soma o {@code ganho}, e tira dele o dízimo que ele mesmo gera.
 *
 * <p><b>O {@code pendente} da meta entra uma vez só.</b> A meta de hoje o pede inteiro, mas, ganho
 * uma vez, ele não é pedido de novo no dia seguinte: multiplicá-lo pelos dias inventaria dinheiro.
 *
 * <p><b>O gasto do dia a dia usa a média por dia do calendário</b>, e não o {@code porDia} do
 * {@link CustoDiario}: aquele é o quanto se gasta num dia em que se gasta, bom para a meta, e
 * aplicado a todos os dias passaria do que se gasta de verdade. Conta de amanhã em diante: o de
 * hoje já saiu do saldo, ou não vai sair. Sem categoria escolhida, é zero.
 *
 * <p>A meta também junta para o que vence depois do mês. Por isso a leitura com ela costuma sobrar,
 * e a sobra não é livre: parte dela é das despesas do mês seguinte.
 */
public record ProjecaoDoMes(
    LocalDate fim,
    BigDecimal saldoAtual,
    BigDecimal agendado,
    BigDecimal planejadas,
    BigDecimal dizimo,
    BigDecimal gastoDoDiaADia,
    int diasDeGasto,
    BigDecimal semNovasReceitas,
    int diasDeTrabalho,
    BigDecimal metaPorDia,
    BigDecimal pendente,
    BigDecimal ganho,
    BigDecimal dizimoDoGanho,
    BigDecimal comAMeta
) {

    /**
     * @param agendado o que os lançamentos com data de amanhã até o fim do mês mudam no saldo
     */
    public static ProjecaoDoMes calcular(PlanoDePagamento plano, BigDecimal agendado, CalendarioDeTrabalho calendario) {
        LocalDate hoje = plano.hoje();
        LocalDate fim = hoje.withDayOfMonth(hoje.lengthOfMonth());

        BigDecimal planejadas = plano.itens().stream()
            .map(PlanoDePagamento.ItemDoPlano::despesa)
            .filter(DespesaPlanejada.class::isInstance)
            .filter(despesa -> !despesa.getPrazo().isAfter(fim))
            .map(CompromissoDoPlano::getValor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dizimo = plano.dizimos().stream()
            .map(DizimoDoMes::restante)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        int diasDeGasto = (int) ChronoUnit.DAYS.between(hoje, fim);
        BigDecimal gastoDoDiaADia = plano.custoDiario() == null ? BigDecimal.ZERO : plano.custoDiario().total()
            .multiply(BigDecimal.valueOf(diasDeGasto))
            .divide(BigDecimal.valueOf(CustoDiario.JANELA_EM_DIAS), 2, RoundingMode.HALF_UP);

        BigDecimal semNovasReceitas = plano.saldoAtual().add(agendado)
            .subtract(planejadas).subtract(dizimo).subtract(gastoDoDiaADia);

        // O calendário deixa a ponta final de fora, e o último dia do mês também é de trabalho.
        int diasDeTrabalho = calendario.contarDias(hoje, fim.plusDays(1));
        BigDecimal metaPorDia = plano.metaDiaria().subtract(plano.pendente());
        BigDecimal ganho = diasDeTrabalho == 0
            ? BigDecimal.ZERO
            : plano.pendente().add(metaPorDia.multiply(BigDecimal.valueOf(diasDeTrabalho)));
        BigDecimal dizimoDoGanho = plano.dizimos().stream()
            .map(doMes -> doMes.comMaisReceita(ganho).restante().subtract(doMes.restante()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ProjecaoDoMes(
            fim, plano.saldoAtual(), agendado, planejadas, dizimo, gastoDoDiaADia, diasDeGasto, semNovasReceitas,
            diasDeTrabalho, metaPorDia, plano.pendente(), ganho, dizimoDoGanho,
            semNovasReceitas.add(ganho).subtract(dizimoDoGanho)
        );
    }
}
