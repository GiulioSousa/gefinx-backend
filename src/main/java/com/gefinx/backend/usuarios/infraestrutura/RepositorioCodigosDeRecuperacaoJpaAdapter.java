package com.gefinx.backend.usuarios.infraestrutura;

import com.gefinx.backend.usuarios.dominio.CodigoDeRecuperacao;
import com.gefinx.backend.usuarios.dominio.RepositorioCodigosDeRecuperacao;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class RepositorioCodigosDeRecuperacaoJpaAdapter implements RepositorioCodigosDeRecuperacao {

    private final CodigoDeRecuperacaoSpringDataRepository springDataRepository;

    public RepositorioCodigosDeRecuperacaoJpaAdapter(CodigoDeRecuperacaoSpringDataRepository springDataRepository) {
        this.springDataRepository = springDataRepository;
    }

    @Override
    public Optional<CodigoDeRecuperacao> buscarPorHash(String hash) {
        return springDataRepository.findById(hash).map(CodigoDeRecuperacaoJpaEntity::paraDominio);
    }

    @Override
    public List<CodigoDeRecuperacao> listarDoUsuario(Long usuarioId) {
        return springDataRepository.findByUsuarioId(usuarioId).stream()
            .map(CodigoDeRecuperacaoJpaEntity::paraDominio)
            .toList();
    }

    /** O {@code DELETE} em massa vai ao banco na hora; os {@code INSERT} saem depois, no flush. */
    @Override
    public void substituirDoUsuario(Long usuarioId, List<CodigoDeRecuperacao> codigos) {
        springDataRepository.excluirDoUsuario(usuarioId);
        springDataRepository.saveAll(codigos.stream().map(CodigoDeRecuperacaoJpaEntity::deDominio).toList());
    }

    @Override
    public boolean marcarUsado(String hash, Instant instante) {
        return springDataRepository.marcarUsado(hash, CodigoDeRecuperacaoJpaEntity.paraBanco(instante)) == 1;
    }
}
