package com.gefinx.backend.usuarios.dominio.excecoes;

/**
 * O token de renovação não serve mais: ausente, vencido, encerrado ou copiado.
 *
 * <p>A mensagem é a mesma em todos os casos. Dizer a quem apresentou um token copiado que ele foi
 * detectado só ensinaria o atacante a esperar o dono parar de usar a sessão.
 */
public class SessaoExpiradaException extends RuntimeException {

    public SessaoExpiradaException() {
        super("Sessão expirada. Entre novamente.");
    }
}
