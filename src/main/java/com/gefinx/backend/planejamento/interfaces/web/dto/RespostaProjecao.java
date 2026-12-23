package com.gefinx.backend.planejamento.interfaces.web.dto;

import com.gefinx.backend.planejamento.dominio.ProjecaoDoMes;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Com quanto o mês deve terminar, com as parcelas da conta. {@code semNovasReceitas} é saldo +
 * agendado − planejadas − dízimo − gasto do dia a dia; {@code comAMeta} soma a ela o {@code ganho}
 * e tira o {@code dizimoDoGanho}. O ganho é o {@code pendente} uma vez mais {@code metaPorDia} em
 * cada dia de trabalho que falta.
 */
public record RespostaProjecao(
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

    public static RespostaProjecao apartirDoDominio(ProjecaoDoMes projecao) {
        return new RespostaProjecao(
            projecao.fim(), projecao.saldoAtual(), projecao.agendado(), projecao.planejadas(), projecao.dizimo(),
            projecao.gastoDoDiaADia(), projecao.diasDeGasto(), projecao.semNovasReceitas(), projecao.diasDeTrabalho(),
            projecao.metaPorDia(), projecao.pendente(), projecao.ganho(), projecao.dizimoDoGanho(), projecao.comAMeta()
        );
    }
}
