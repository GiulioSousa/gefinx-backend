package com.gefinx.backend.usuarios.infraestrutura;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface CodigoDeRecuperacaoSpringDataRepository extends JpaRepository<CodigoDeRecuperacaoJpaEntity, String> {

    List<CodigoDeRecuperacaoJpaEntity> findByUsuarioId(Long usuarioId);

    /** {@code DELETE} direto, como em {@link TokenDeRenovacaoSpringDataRepository}. */
    @Modifying
    @Query("DELETE FROM CodigoDeRecuperacaoJpaEntity c WHERE c.usuarioId = :usuarioId")
    int excluirDoUsuario(@Param("usuarioId") Long usuarioId);

    /**
     * O {@code clearAutomatically} esvazia o contexto de persistência depois do {@code UPDATE}. Sem
     * ele, o código lido antes continuaria na memória como disponível, e a contagem dos que restam,
     * feita logo depois, o contaria de novo.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE CodigoDeRecuperacaoJpaEntity c SET c.usadoEm = :instante
        WHERE c.hash = :hash AND c.usadoEm IS NULL
        """)
    int marcarUsado(@Param("hash") String hash, @Param("instante") LocalDateTime instante);
}
