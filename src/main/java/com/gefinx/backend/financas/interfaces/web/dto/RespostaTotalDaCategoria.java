package com.gefinx.backend.financas.interfaces.web.dto;

import com.gefinx.backend.financas.aplicacao.RelatorioService.TotalDaCategoria;

import java.math.BigDecimal;

/**
 * {@code mediaAnterior} é a média da categoria nos 3 meses antes do pedido, dividida pelos
 * {@code mesesNaMedia} em que houve algum movimento; nula quando não houve nenhum.
 */
public record RespostaTotalDaCategoria(
    Long categoriaId,
    String nome,
    BigDecimal total,
    BigDecimal mediaAnterior,
    int mesesNaMedia
) {

    public static RespostaTotalDaCategoria apartirDoTotal(TotalDaCategoria total) {
        return new RespostaTotalDaCategoria(
            total.categoriaId(), total.nome(), total.total(), total.mediaAnterior(), total.mesesNaMedia());
    }
}
