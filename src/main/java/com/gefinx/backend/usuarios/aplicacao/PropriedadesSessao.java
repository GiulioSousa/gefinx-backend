package com.gefinx.backend.usuarios.aplicacao;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Objects;

/**
 * Os prazos do token de renovação. O do JWT continua em {@code gefinx.jwt.expiracao-minutos}.
 *
 * @param inatividade  quanto a sessão sobrevive sem uso; cada renovação recomeça a contagem
 * @param teto         quanto a sessão dura desde o login, por mais que seja usada
 * @param cookieSeguro o atributo {@code Secure} do cookie. Desligar só serve para abrir o
 *                     desenvolvimento por um endereço da rede local, sem HTTPS: os navegadores
 *                     já aceitam cookie seguro em {@code http://localhost}
 */
@ConfigurationProperties(prefix = "gefinx.sessao")
public record PropriedadesSessao(Duration inatividade, Duration teto, boolean cookieSeguro) {

    public PropriedadesSessao {
        Objects.requireNonNull(inatividade, "gefinx.sessao.inatividade");
        Objects.requireNonNull(teto, "gefinx.sessao.teto");
        if (inatividade.isNegative() || inatividade.isZero() || teto.isNegative() || teto.isZero()) {
            throw new IllegalArgumentException("Os prazos da sessão precisam ser positivos");
        }
    }
}
