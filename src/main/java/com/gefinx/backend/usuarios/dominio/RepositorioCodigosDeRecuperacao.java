package com.gefinx.backend.usuarios.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RepositorioCodigosDeRecuperacao {

    Optional<CodigoDeRecuperacao> buscarPorHash(String hash);

    /** O conjunto atual do usuário, usados inclusive. Vazio se ele nunca gerou um. */
    List<CodigoDeRecuperacao> listarDoUsuario(Long usuarioId);

    /** Apaga o conjunto anterior inteiro e grava o novo no lugar. */
    void substituirDoUsuario(Long usuarioId, List<CodigoDeRecuperacao> codigos);

    /**
     * Marca o código como usado, mas só se ninguém o usou antes.
     *
     * <p>A condição vai no próprio {@code UPDATE}, como na rotação do token de renovação: duas
     * recuperações simultâneas com o mesmo código leriam as duas "disponível", e as duas trocariam
     * a senha. Assim, só uma consegue.
     *
     * @return se foi esta chamada que marcou
     */
    boolean marcarUsado(String hash, Instant instante);
}
