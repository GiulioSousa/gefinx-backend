package com.gefinx.backend.usuarios.interfaces.web.dto;

/**
 * A resposta do login, mais quantos códigos restam, para a tela avisar quando estiverem acabando.
 */
public record RespostaRecuperacao(String token, String usuario, int codigosRestantes) {
}
