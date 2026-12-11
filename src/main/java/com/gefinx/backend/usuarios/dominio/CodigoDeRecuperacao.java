package com.gefinx.backend.usuarios.dominio;

import java.time.Instant;

/**
 * Um código de recuperação, como o banco o guarda: só o hash. O texto em claro existe uma vez, na
 * resposta de quem gerou o conjunto.
 *
 * @param usadoEm {@code null} enquanto o código ainda serve
 */
public record CodigoDeRecuperacao(String hash, Long usuarioId, Instant geradoEm, Instant usadoEm) {

    public boolean disponivel() {
        return usadoEm == null;
    }
}
