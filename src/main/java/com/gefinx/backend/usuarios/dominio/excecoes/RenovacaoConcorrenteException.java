package com.gefinx.backend.usuarios.dominio.excecoes;

/**
 * Outra renovação, quase ao mesmo tempo, acabou de trocar o token apresentado.
 *
 * <p>Acontece com duas abas abertas, que dividem o cookie. Não é erro de quem pediu: o cookie dele
 * já foi atualizado pela resposta da outra aba, e repetir o pedido resolve.
 */
public class RenovacaoConcorrenteException extends RuntimeException {

    public RenovacaoConcorrenteException() {
        super("A sessão acabou de ser renovada por outra aba. Tente novamente.");
    }
}
