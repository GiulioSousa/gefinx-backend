package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.compartilhado.seguranca.UsuarioAutenticado;
import com.gefinx.backend.usuarios.aplicacao.CodigosDeRecuperacaoService;
import com.gefinx.backend.usuarios.interfaces.web.dto.RequisicaoGerarCodigos;
import com.gefinx.backend.usuarios.interfaces.web.dto.RespostaCodigosGerados;
import com.gefinx.backend.usuarios.interfaces.web.dto.RespostaSituacaoDosCodigos;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Os códigos de recuperação de quem está na sessão. Fora de {@code /api/auth/**} pelo motivo do
 * {@link SessaoController}: ali tudo é público, e o id sai do token, nunca da requisição. Usar um
 * código é que é público, em {@code POST /api/auth/recuperar}.
 */
@RestController
@RequestMapping("/api/conta/codigos-de-recuperacao")
public class CodigosDeRecuperacaoController {

    private final CodigosDeRecuperacaoService codigosService;

    public CodigosDeRecuperacaoController(CodigosDeRecuperacaoService codigosService) {
        this.codigosService = codigosService;
    }

    @GetMapping
    public RespostaSituacaoDosCodigos situacao() {
        var situacao = codigosService.situacao(UsuarioAutenticado.obterId());
        return new RespostaSituacaoDosCodigos(situacao.total(), situacao.restantes(), situacao.geradosEm());
    }

    /** Sem cache: a resposta traz os códigos em claro, e não deve ficar guardada em lugar nenhum. */
    @PostMapping
    public ResponseEntity<RespostaCodigosGerados> gerar(@Valid @RequestBody RequisicaoGerarCodigos requisicao) {
        var codigos = codigosService.gerar(UsuarioAutenticado.obterId(), requisicao.senha());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new RespostaCodigosGerados(codigos));
    }
}
