package com.gefinx.backend.usuarios.dominio.excecoes;

/**
 * A mesma mensagem para usuário inexistente, código errado, código já usado e código de outra
 * conta, pelo motivo de {@link CredenciaisInvalidasException}: distinguir os casos diria a quem
 * sonda quais contas existem. A trilha de auditoria distingue.
 */
public class CodigoDeRecuperacaoInvalidoException extends RuntimeException {

    public CodigoDeRecuperacaoInvalidoException() {
        super("Usuário ou código de recuperação inválidos");
    }
}
