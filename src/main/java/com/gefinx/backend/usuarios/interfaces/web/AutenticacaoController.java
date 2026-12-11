package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.compartilhado.excecoes.ErroResposta;
import com.gefinx.backend.usuarios.aplicacao.AutenticacaoService;
import com.gefinx.backend.usuarios.aplicacao.CodigosDeRecuperacaoService;
import com.gefinx.backend.usuarios.aplicacao.CodigosDeRecuperacaoService.SenhaRecuperada;
import com.gefinx.backend.usuarios.aplicacao.SessaoService;
import com.gefinx.backend.usuarios.aplicacao.SessaoService.SessaoAtiva;
import com.gefinx.backend.usuarios.dominio.Usuario;
import com.gefinx.backend.usuarios.dominio.excecoes.SessaoExpiradaException;
import com.gefinx.backend.usuarios.infraestrutura.JwtService;
import com.gefinx.backend.usuarios.interfaces.web.dto.RequisicaoLogin;
import com.gefinx.backend.usuarios.interfaces.web.dto.RequisicaoRecuperacao;
import com.gefinx.backend.usuarios.interfaces.web.dto.RespostaAutenticacao;
import com.gefinx.backend.usuarios.interfaces.web.dto.RespostaRecuperacao;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Login, renovação, recuperação de senha e saída. O cadastro pela API deixou de existir: sem verificação de e-mail, a
 * rota aberta deixava qualquer um que alcançasse o endereço criar conta e usar o sistema, e
 * verificar endereço exigiria um canal de envio que o projeto não tem. As contas passam a nascer
 * no banco, por quem opera — ver backend/db/criar-usuario.sql.
 *
 * <p>Toda resposta de sessão traz duas coisas: o JWT, no corpo, que a tela guarda só na memória e
 * manda no cabeçalho {@code Authorization}; e o token de renovação, no cookie
 * {@link CookieDeRenovacao}, que a tela não enxerga.
 */
@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {

    private final AutenticacaoService autenticacaoService;
    private final CodigosDeRecuperacaoService codigosService;
    private final SessaoService sessaoService;
    private final JwtService jwtService;
    private final CookieDeRenovacao cookieDeRenovacao;

    public AutenticacaoController(
        AutenticacaoService autenticacaoService,
        CodigosDeRecuperacaoService codigosService,
        SessaoService sessaoService,
        JwtService jwtService,
        CookieDeRenovacao cookieDeRenovacao
    ) {
        this.autenticacaoService = autenticacaoService;
        this.codigosService = codigosService;
        this.sessaoService = sessaoService;
        this.jwtService = jwtService;
        this.cookieDeRenovacao = cookieDeRenovacao;
    }

    @PostMapping("/login")
    public ResponseEntity<RespostaAutenticacao> login(@Valid @RequestBody RequisicaoLogin requisicao) {
        Usuario usuario = autenticacaoService.autenticar(requisicao.usuario(), requisicao.senha());
        SessaoAtiva sessao = sessaoService.iniciar(usuario, Instant.now());
        return responder(sessao, jwtService.gerarToken(usuario));
    }

    /**
     * Troca o token do cookie por outro e devolve um JWT novo. É a única rota que a tela chama
     * sem JWT além do login: ao abrir a página, a memória está vazia, e é daqui que a sessão volta.
     *
     * <p>Recusada, a resposta apaga o cookie, para o navegador não insistir com um token morto.
     */
    @PostMapping("/renovar")
    public ResponseEntity<?> renovar(@CookieValue(name = CookieDeRenovacao.NOME, required = false) String token) {
        try {
            SessaoAtiva sessao = sessaoService.renovar(token);
            return responder(sessao, jwtService.gerarToken(sessao.usuario()));
        } catch (SessaoExpiradaException excecao) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, cookieDeRenovacao.apagar())
                .body(new ErroResposta(HttpStatus.UNAUTHORIZED.value(), excecao.getMessage()));
        }
    }

    /**
     * Troca a senha com um código de recuperação e já entra, como o login: a recuperação encerra
     * todas as sessões, e a nova é emitida um milissegundo depois da marca, como na troca de senha.
     */
    @PostMapping("/recuperar")
    public ResponseEntity<RespostaRecuperacao> recuperar(@Valid @RequestBody RequisicaoRecuperacao requisicao) {
        SenhaRecuperada recuperada = codigosService.recuperar(
            requisicao.usuario(), requisicao.codigo(), requisicao.novaSenha()
        );
        Instant emissao = recuperada.sessoesValidasApos().plusMillis(1);
        SessaoAtiva sessao = sessaoService.iniciar(recuperada.usuario(), emissao);
        String jwt = jwtService.gerarToken(recuperada.usuario(), emissao);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookieDeRenovacao.criar(sessao))
            .body(new RespostaRecuperacao(jwt, recuperada.usuario().getUsuario(), recuperada.codigosRestantes()));
    }

    /**
     * Encerra a sessão deste navegador, e só ela. "Sair de todos os dispositivos" continua em
     * {@code DELETE /api/sessoes}.
     *
     * <p>Não exige JWT: quem sai com o JWT já vencido também precisa conseguir apagar o cookie.
     */
    @PostMapping("/sair")
    public ResponseEntity<Void> sair(@CookieValue(name = CookieDeRenovacao.NOME, required = false) String token) {
        sessaoService.encerrar(token);
        return ResponseEntity.noContent()
            .header(HttpHeaders.SET_COOKIE, cookieDeRenovacao.apagar())
            .build();
    }

    private ResponseEntity<RespostaAutenticacao> responder(SessaoAtiva sessao, String jwt) {
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookieDeRenovacao.criar(sessao))
            .body(new RespostaAutenticacao(jwt, sessao.usuario().getUsuario()));
    }
}
