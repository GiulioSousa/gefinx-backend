package com.gefinx.backend.usuarios.aplicacao;

import com.gefinx.backend.compartilhado.auditoria.Auditoria;
import com.gefinx.backend.usuarios.dominio.ControleDeSessoes;
import com.gefinx.backend.usuarios.dominio.RepositorioTokensDeRenovacao;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EncerrarSessoesService {

    private final ControleDeSessoes controleDeSessoes;
    private final RepositorioTokensDeRenovacao repositorioTokens;

    public EncerrarSessoesService(ControleDeSessoes controleDeSessoes, RepositorioTokensDeRenovacao repositorioTokens) {
        this.controleDeSessoes = controleDeSessoes;
        this.repositorioTokens = repositorioTokens;
    }

    /**
     * Encerra todas as sessões do usuário, inclusive a que fez o pedido — é o que se espera
     * de "sair de todos os dispositivos", e deixar a atual de fora daria a impressão falsa de
     * que ela é de algum modo especial.
     *
     * <p>A marca de revogação derruba os JWTs; apagar os tokens de renovação impede que algum
     * aparelho emita um JWT novo depois dela.
     */
    @Transactional
    public void executar(Long usuarioId) {
        controleDeSessoes.encerrarTodas(usuarioId);
        repositorioTokens.excluirDoUsuario(usuarioId);
        Auditoria.LOG.info("sessoes encerradas usuario={}", usuarioId);
    }
}
