package com.gefinx.backend.planejamento.interfaces.web;

import com.gefinx.backend.compartilhado.seguranca.UsuarioAutenticado;
import com.gefinx.backend.planejamento.aplicacao.DizimoService;
import com.gefinx.backend.planejamento.aplicacao.PlanejamentoService;
import com.gefinx.backend.planejamento.interfaces.web.dto.RequisicaoDizimo;
import com.gefinx.backend.planejamento.interfaces.web.dto.RequisicaoPagamento;
import com.gefinx.backend.planejamento.interfaces.web.dto.RespostaDizimo;
import com.gefinx.backend.planejamento.interfaces.web.dto.RespostaDizimoDoHistorico;
import com.gefinx.backend.planejamento.interfaces.web.dto.RespostaPagamento;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;

/**
 * A configuração e as frações do dízimo. O valor do mês de hoje, com as frações, vem em
 * {@code GET /api/planejamento}, junto do plano que ele disputa; aqui fica o histórico, mês a mês.
 */
@RestController
@RequestMapping("/api/planejamento/dizimo")
public class DizimoController {

    private final DizimoService dizimoService;
    private final PlanejamentoService planejamentoService;

    public DizimoController(DizimoService dizimoService, PlanejamentoService planejamentoService) {
        this.dizimoService = dizimoService;
        this.planejamentoService = planejamentoService;
    }

    @GetMapping
    public RespostaDizimo configuracao() {
        return configuracao(UsuarioAutenticado.obterId());
    }

    /** Do início escolhido até o mês de hoje, em ordem. Vazio quando o dízimo não está ativo. */
    @GetMapping("/historico")
    public List<RespostaDizimoDoHistorico> historico() {
        return dizimoService.meses(UsuarioAutenticado.obterId()).stream()
            .map(RespostaDizimoDoHistorico::apartirDoDominio)
            .toList();
    }

    @PutMapping
    public RespostaDizimo configurar(@Valid @RequestBody RequisicaoDizimo requisicao) {
        Long usuarioId = UsuarioAutenticado.obterId();
        dizimoService.configurar(usuarioId, requisicao.inicio(), requisicao.categoriasDeduzidas());
        return configuracao(usuarioId);
    }

    /** Uma fração do dízimo do mês ("2026-12"). Valor acima do restante é aceito: a sobra é oferta. */
    @PostMapping("/{mes}/pagamentos")
    public ResponseEntity<RespostaPagamento> pagar(
        @PathVariable @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes,
        @Valid @RequestBody RequisicaoPagamento requisicao
    ) {
        Long transacaoId = dizimoService.pagar(
            UsuarioAutenticado.obterId(), mes, requisicao.descricao(), requisicao.valor(),
            requisicao.dataTransacao(), requisicao.categoriaId(), requisicao.contaId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(new RespostaPagamento(transacaoId));
    }

    /** Desfaz a fração: a transação é excluída, e o mês volta a dever o que ela pagava. */
    @DeleteMapping("/pagamentos/{transacaoId}")
    public ResponseEntity<Void> desfazerPagamento(@PathVariable Long transacaoId) {
        dizimoService.desfazerPagamento(UsuarioAutenticado.obterId(), transacaoId);
        return ResponseEntity.noContent().build();
    }

    private RespostaDizimo configuracao(Long usuarioId) {
        Set<Long> deduzidas = dizimoService.categoriasDeduzidas(usuarioId);
        return new RespostaDizimo(
            dizimoService.inicio(usuarioId).map(YearMonth::toString).orElse(null),
            planejamentoService.listarCategoriasDeDespesa(usuarioId).stream()
                .map(categoria -> new RespostaDizimo.Categoria(
                    categoria.id(), categoria.nome(), deduzidas.contains(categoria.id())))
                .toList()
        );
    }
}
