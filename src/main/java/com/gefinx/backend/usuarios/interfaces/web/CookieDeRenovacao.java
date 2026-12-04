package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.usuarios.aplicacao.PropriedadesSessao;
import com.gefinx.backend.usuarios.aplicacao.SessaoService.SessaoAtiva;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * O cookie que leva o token de renovação.
 *
 * <ul>
 *   <li>{@code HttpOnly}: o JavaScript da página não o lê. É a razão de ele existir: um script
 *       injetado consegue usar o JWT enquanto a aba está aberta, mas não leva a sessão embora.</li>
 *   <li>{@code SameSite=Strict}: nunca vai numa requisição que parte de outro site. É o que
 *       dispensa proteção contra CSRF em {@code /renovar} e {@code /sair}.</li>
 *   <li>{@code Path=/api/auth}: só acompanha as rotas de autenticação, e não o resto da API, que
 *       continua autenticada pelo JWT no cabeçalho.</li>
 *   <li>{@code Secure}: só por HTTPS, salvo quando a configuração o desliga.</li>
 * </ul>
 */
@Component
public class CookieDeRenovacao {

    public static final String NOME = "gefinx_renovacao";
    static final String CAMINHO = "/api/auth";

    private final boolean seguro;

    public CookieDeRenovacao(PropriedadesSessao propriedades) {
        this.seguro = propriedades.cookieSeguro();
    }

    /** Dura o mesmo que o token: um cookie que sobrevivesse a ele só faria renovações recusadas. */
    public String criar(SessaoAtiva sessao) {
        Duration validade = Duration.between(Instant.now(), sessao.expiraEm());
        return base(sessao.tokenDeRenovacao()).maxAge(validade.isNegative() ? Duration.ZERO : validade).build().toString();
    }

    /** Para o "Sair" e para quando a renovação é recusada: o navegador apaga o cookie. */
    public String apagar() {
        return base("").maxAge(Duration.ZERO).build().toString();
    }

    private ResponseCookie.ResponseCookieBuilder base(String valor) {
        return ResponseCookie.from(NOME, valor)
            .httpOnly(true)
            .secure(seguro)
            .sameSite("Strict")
            .path(CAMINHO);
    }
}
