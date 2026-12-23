package com.gefinx.backend.planejamento.interfaces.web.dto;

import com.gefinx.backend.planejamento.dominio.Pontualidade;

import java.util.List;

/**
 * As planejadas do período, pelo prazo. {@code diasDeAtraso} é a soma, e não a média.
 * {@code etiquetaId} nulo é o grupo das que não têm etiqueta.
 */
public record RespostaPontualidade(Contagem total, List<PorEtiqueta> etiquetas) {

    public record Contagem(int noPrazo, int comAtraso, int vencidas, long diasDeAtraso) {
    }

    public record PorEtiqueta(Long etiquetaId, Contagem contagem) {
    }

    public static RespostaPontualidade apartirDoDominio(Pontualidade pontualidade) {
        return new RespostaPontualidade(
            contagem(pontualidade.total()),
            pontualidade.etiquetas().stream()
                .map(grupo -> new PorEtiqueta(grupo.etiquetaId(), contagem(grupo.contagem())))
                .toList()
        );
    }

    private static Contagem contagem(Pontualidade.Contagem contagem) {
        return new Contagem(contagem.noPrazo(), contagem.comAtraso(), contagem.vencidas(), contagem.diasDeAtraso());
    }
}
