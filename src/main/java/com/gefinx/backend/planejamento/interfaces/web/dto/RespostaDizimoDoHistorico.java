package com.gefinx.backend.planejamento.interfaces.web.dto;

import com.gefinx.backend.planejamento.dominio.DizimoDoMes;

import java.math.BigDecimal;

/**
 * Um mês do histórico do dízimo. {@code levado} é o que um mês passado deixou de pagar, e é o
 * {@code anterior} do mês seguinte; {@code restante} só existe no mês de hoje. {@code oferta} é o
 * que se pagou acima do devido somado ao anterior.
 */
public record RespostaDizimoDoHistorico(
    String mes,
    BigDecimal base,
    BigDecimal devido,
    BigDecimal anterior,
    BigDecimal pago,
    BigDecimal restante,
    BigDecimal levado,
    BigDecimal oferta
) {

    public static RespostaDizimoDoHistorico apartirDoDominio(DizimoDoMes dizimo) {
        return new RespostaDizimoDoHistorico(
            dizimo.mes().toString(), dizimo.base(), dizimo.devido(), dizimo.anterior(), dizimo.pago(),
            dizimo.restante(), dizimo.levado(), dizimo.oferta()
        );
    }
}
