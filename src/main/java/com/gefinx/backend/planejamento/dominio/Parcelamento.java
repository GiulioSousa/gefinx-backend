package com.gefinx.backend.planejamento.dominio;

import com.gefinx.backend.planejamento.dominio.excecoes.ParcelasRecusadasException;

/**
 * Em que ponto de uma série com fim está uma ocorrência: {@code parcela} de {@code total}, como a
 * compra parcelada no cartão ou a mensalidade de um curso. A despesa sem fim não tem
 * parcelamento: o campo dela fica nulo.
 *
 * <p>Aqui fica só o que depende dos dois números juntos. O limite de cada um sozinho, de 1 a
 * 999, é conferido na borda, e o que depende da repetição, na {@link DespesaPlanejada}.
 */
public record Parcelamento(int parcela, int total) {

    public Parcelamento {
        if (parcela > total) {
            throw new ParcelasRecusadasException("parcela", "A parcela não pode passar do total de parcelas");
        }
    }

    /** Os dois números como chegam da borda: os dois nulos dão nenhum parcelamento, e um só é recusado. */
    public static Parcelamento de(Integer parcela, Integer total) {
        if (parcela == null && total == null) {
            return null;
        }
        if (parcela == null || total == null) {
            throw new ParcelasRecusadasException(
                parcela == null ? "parcela" : "totalDeParcelas",
                "Informe a parcela e o total de parcelas, ou nenhum dos dois"
            );
        }
        return new Parcelamento(parcela, total);
    }

    public boolean eUltima() {
        return parcela == total;
    }

    /** A parcela seguinte. Só existe antes da última. */
    public Parcelamento seguinte() {
        return new Parcelamento(parcela + 1, total);
    }

    /** Esta mesma parcela, agora a última: a série acaba nela. */
    public Parcelamento comoUltima() {
        return new Parcelamento(parcela, parcela);
    }
}
