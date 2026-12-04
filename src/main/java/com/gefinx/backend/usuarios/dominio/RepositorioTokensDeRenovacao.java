package com.gefinx.backend.usuarios.dominio;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RepositorioTokensDeRenovacao {

    Optional<TokenDeRenovacao> buscarPorHash(String hash);

    void salvar(TokenDeRenovacao token);

    /**
     * Marca o token como trocado, mas só se ninguém o marcou antes.
     *
     * <p>A condição vai no próprio {@code UPDATE}, e não numa leitura anterior: duas renovações
     * simultâneas com o mesmo token leriam as duas "ainda não trocado", e as duas emitiriam um
     * sucessor. Assim, só uma consegue.
     *
     * @return se foi esta chamada que marcou
     */
    boolean marcarSubstituido(String hash, Instant instante);

    /** Encerra uma sessão: apaga todos os tokens descendentes do mesmo login. */
    void excluirSessao(UUID sessao);

    /** Encerra todas as sessões do usuário. */
    void excluirDoUsuario(Long usuarioId);

    /** Limpeza: os vencidos não renovam nem servem para detectar cópia que ainda importe. */
    void excluirVencidos(Long usuarioId, Instant agora);
}
