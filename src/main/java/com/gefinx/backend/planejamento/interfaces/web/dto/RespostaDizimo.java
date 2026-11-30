package com.gefinx.backend.planejamento.interfaces.web.dto;

import java.util.List;

/**
 * A configuração do dízimo: {@code inicio} ("2026-12") nulo quando não está ativo, e todas as
 * categorias de despesa, cada uma dizendo se desconta da base — a lista que a tela mostra para
 * marcar.
 */
public record RespostaDizimo(String inicio, List<Categoria> categorias) {

    public record Categoria(Long id, String nome, boolean deduzida) {
    }
}
