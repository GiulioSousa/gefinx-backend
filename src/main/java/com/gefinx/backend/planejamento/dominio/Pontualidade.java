package com.gefinx.backend.planejamento.dominio;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * As despesas planejadas de um período, pelo prazo: quantas foram pagas até o dia do vencimento,
 * quantas depois, e quantas venceram e ainda não foram pagas. No total e em cada etiqueta.
 *
 * <p>Uma despesa com duas etiquetas conta nas duas, e por isso a soma das etiquetas pode passar do
 * total. As sem etiqueta vêm num grupo só, com {@code etiquetaId} nulo, sempre por último.
 */
public record Pontualidade(Contagem total, List<PorEtiqueta> etiquetas) {

    /** {@code diasDeAtraso} é a soma dos dias das pagas com atraso; a média é ela por {@code comAtraso}. */
    public record Contagem(int noPrazo, int comAtraso, int vencidas, long diasDeAtraso) {

        private static final Contagem VAZIA = new Contagem(0, 0, 0, 0);

        public int despesas() {
            return noPrazo + comAtraso + vencidas;
        }

        private Contagem mais(Contagem outra) {
            return new Contagem(
                noPrazo + outra.noPrazo, comAtraso + outra.comAtraso,
                vencidas + outra.vencidas, diasDeAtraso + outra.diasDeAtraso
            );
        }
    }

    public record PorEtiqueta(Long etiquetaId, Contagem contagem) {
    }

    /**
     * @param pagas    as pagas do período. A que perdeu a transação entre as duas leituras fica de
     *                 fora: sem a data do pagamento, não há como dizer se foi no prazo
     * @param vencidas as pendentes do período cujo prazo já passou
     */
    public static Pontualidade calcular(List<DespesaPaga> pagas, List<DespesaPlanejada> vencidas) {
        Contagem total = Contagem.VAZIA;
        Map<Long, Contagem> porEtiqueta = new HashMap<>();

        for (DespesaPaga paga : pagas) {
            if (paga.pagamento().isEmpty()) {
                continue;
            }
            Contagem uma = paga.pagaComAtraso()
                ? new Contagem(0, 1, 0, ChronoUnit.DAYS.between(paga.despesa().getPrazo(), paga.pagamento().get().data()))
                : new Contagem(1, 0, 0, 0);
            total = total.mais(uma);
            somarNasEtiquetas(porEtiqueta, paga.despesa(), uma);
        }
        for (DespesaPlanejada vencida : vencidas) {
            Contagem uma = new Contagem(0, 0, 1, 0);
            total = total.mais(uma);
            somarNasEtiquetas(porEtiqueta, vencida, uma);
        }

        List<PorEtiqueta> etiquetas = new ArrayList<>();
        porEtiqueta.forEach((etiquetaId, contagem) -> etiquetas.add(new PorEtiqueta(etiquetaId, contagem)));
        etiquetas.sort(Comparator
            .comparing((PorEtiqueta grupo) -> grupo.etiquetaId() == null)
            .thenComparing(grupo -> -grupo.contagem().despesas())
            .thenComparing(PorEtiqueta::etiquetaId, Comparator.nullsLast(Comparator.naturalOrder())));
        return new Pontualidade(total, List.copyOf(etiquetas));
    }

    private static void somarNasEtiquetas(Map<Long, Contagem> porEtiqueta, DespesaPlanejada despesa, Contagem uma) {
        if (despesa.getEtiquetaIds().isEmpty()) {
            porEtiqueta.merge(null, uma, Contagem::mais);
        }
        despesa.getEtiquetaIds().forEach(etiquetaId -> porEtiqueta.merge(etiquetaId, uma, Contagem::mais));
    }
}
