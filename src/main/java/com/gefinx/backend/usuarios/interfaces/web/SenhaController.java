package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.compartilhado.seguranca.UsuarioAutenticado;
import com.gefinx.backend.usuarios.aplicacao.SessaoService;
import com.gefinx.backend.usuarios.aplicacao.SessaoService.SessaoAtiva;
import com.gefinx.backend.usuarios.aplicacao.TrocarSenhaService;
import com.gefinx.backend.usuarios.aplicacao.TrocarSenhaService.SenhaTrocada;
import com.gefinx.backend.usuarios.infraestrutura.JwtService;
import com.gefinx.backend.usuarios.interfaces.web.dto.RequisicaoTrocaDeSenha;
import com.gefinx.backend.usuarios.interfaces.web.dto.RespostaAutenticacao;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * A senha de quem está na sessão. Fora de {@code /api/auth/**} pelo mesmo motivo do
 * {@link SessaoController}: ali tudo é público, e o id sai do token, nunca da requisição.
 */
@RestController
@RequestMapping("/api/conta")
public class SenhaController {

    private final TrocarSenhaService trocarSenhaService;
    private final SessaoService sessaoService;
    private final JwtService jwtService;
    private final CookieDeRenovacao cookieDeRenovacao;

    public SenhaController(
        TrocarSenhaService trocarSenhaService,
        SessaoService sessaoService,
        JwtService jwtService,
        CookieDeRenovacao cookieDeRenovacao
    ) {
        this.trocarSenhaService = trocarSenhaService;
        this.sessaoService = sessaoService;
        this.jwtService = jwtService;
        this.cookieDeRenovacao = cookieDeRenovacao;
    }

    /**
     * Responde com uma sessão nova, como o login: a troca encerra todas as sessões, inclusive a
     * deste pedido, e sem ela a tela cairia no login logo depois de trocar a senha. O JWT e o
     * token de renovação são emitidos um milissegundo depois da marca, para não nascerem já
     * revogados.
     */
    @PutMapping("/senha")
    public ResponseEntity<RespostaAutenticacao> trocarSenha(@Valid @RequestBody RequisicaoTrocaDeSenha requisicao) {
        SenhaTrocada trocada = trocarSenhaService.trocar(
            UsuarioAutenticado.obterId(), requisicao.senhaAtual(), requisicao.novaSenha()
        );
        Instant emissao = trocada.sessoesValidasApos().plusMillis(1);
        SessaoAtiva sessao = sessaoService.iniciar(trocada.usuario(), emissao);
        String token = jwtService.gerarToken(trocada.usuario(), emissao);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookieDeRenovacao.criar(sessao))
            .body(new RespostaAutenticacao(token, trocada.usuario().getUsuario()));
    }
}
