package com.gefinx.backend.usuarios.infraestrutura;

import com.gefinx.backend.usuarios.dominio.RepositorioTokensDeRenovacao;
import com.gefinx.backend.usuarios.dominio.TokenDeRenovacao;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class RepositorioTokensDeRenovacaoJpaAdapter implements RepositorioTokensDeRenovacao {

    private final TokenDeRenovacaoSpringDataRepository springDataRepository;

    public RepositorioTokensDeRenovacaoJpaAdapter(TokenDeRenovacaoSpringDataRepository springDataRepository) {
        this.springDataRepository = springDataRepository;
    }

    @Override
    public Optional<TokenDeRenovacao> buscarPorHash(String hash) {
        return springDataRepository.findById(hash).map(TokenDeRenovacaoJpaEntity::paraDominio);
    }

    @Override
    public void salvar(TokenDeRenovacao token) {
        springDataRepository.save(TokenDeRenovacaoJpaEntity.deDominio(token));
    }

    @Override
    public boolean marcarSubstituido(String hash, Instant instante) {
        return springDataRepository.marcarSubstituido(hash, TokenDeRenovacaoJpaEntity.paraBanco(instante)) == 1;
    }

    @Override
    public void excluirSessao(UUID sessao) {
        springDataRepository.excluirSessao(sessao);
    }

    @Override
    public void excluirDoUsuario(Long usuarioId) {
        springDataRepository.excluirDoUsuario(usuarioId);
    }

    @Override
    public void excluirVencidos(Long usuarioId, Instant agora) {
        springDataRepository.excluirVencidos(usuarioId, TokenDeRenovacaoJpaEntity.paraBanco(agora));
    }
}
