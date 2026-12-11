package com.gefinx.backend.usuarios.interfaces.web.dto;

import com.gefinx.backend.usuarios.dominio.NormalizadorDeUsuario;
import com.gefinx.backend.usuarios.interfaces.web.validacao.SenhaSegura;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param usuario   com o teto e a normalização de {@link RequisicaoLogin}, pelos mesmos motivos
 * @param codigo    com teto folgado, para caber hífens e espaços; o formato é conferido no caso de
 *                  uso, que responde igual a um código errado, e não aqui, onde um {@code 400}
 *                  diferente apontaria qual dos dois campos falhou
 * @param novaSenha com a política de sempre: a recuperação não pode ser um atalho para senha fraca
 */
public record RequisicaoRecuperacao(
    @NotBlank(message = "O usuário é obrigatório")
    @Size(max = 60, message = "O usuário deve ter no máximo 60 caracteres")
    String usuario,

    @NotBlank(message = "O código de recuperação é obrigatório")
    @Size(max = 40, message = "O código de recuperação deve ter no máximo 40 caracteres")
    String codigo,

    @NotBlank(message = "A nova senha é obrigatória") @SenhaSegura String novaSenha
) {

    public RequisicaoRecuperacao {
        usuario = NormalizadorDeUsuario.normalizar(usuario);
    }
}
