package com.gefinx.backend.usuarios.interfaces.web.dto;

import java.time.Instant;

/**
 * @param total     zero se o usuário nunca gerou códigos
 * @param geradosEm {@code null} se o usuário nunca gerou códigos
 */
public record RespostaSituacaoDosCodigos(int total, int restantes, Instant geradosEm) {
}
