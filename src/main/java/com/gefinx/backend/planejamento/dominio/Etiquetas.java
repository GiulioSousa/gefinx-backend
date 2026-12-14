package com.gefinx.backend.planejamento.dominio;

import com.gefinx.backend.planejamento.dominio.excecoes.EtiquetaRecusadaException;

import java.util.List;
import java.util.TreeSet;

/**
 * As marcas visuais de uma despesa: de que cartão é a compra, e mais um ou dois agrupamentos. Não
 * mudam conta nenhuma.
 *
 * <p>É um conjunto: a mesma etiqueta duas vezes é uma só. Os ids ficam em ordem crescente, para
 * que duas despesas com as mesmas etiquetas sejam iguais na comparação.
 */
public record Etiquetas(List<Long> ids) {

    /** O cartão e mais dois agrupamentos: o que cabe na linha do prazo, no celular, sem quebrar. */
    public static final int MAXIMO = 3;

    public static final Etiquetas NENHUMA = new Etiquetas(List.of());

    public Etiquetas {
        ids = ids == null ? List.of() : List.copyOf(new TreeSet<>(ids));
        if (ids.size() > MAXIMO) {
            throw new EtiquetaRecusadaException("etiquetaIds", "Escolha no máximo " + MAXIMO + " etiquetas por despesa");
        }
    }
}
