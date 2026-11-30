package com.gefinx.backend.planejamento.interfaces.web.dto;

import jakarta.validation.constraints.NotNull;

import java.time.YearMonth;
import java.util.Set;

/**
 * A configuração inteira do dízimo. {@code inicio} ("2026-12") nulo desativa; as frações e as
 * categorias ficam guardadas para uma reativação. {@code categoriasDeduzidas} é a escolha
 * inteira, e ausente é recusado, para que um corpo malformado não apague a escolha em silêncio.
 */
public record RequisicaoDizimo(
    YearMonth inicio,

    @NotNull(message = "A lista de categorias é obrigatória")
    Set<@NotNull(message = "O id da categoria é obrigatório") Long> categoriasDeduzidas
) {
}
