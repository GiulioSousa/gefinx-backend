package com.gefinx.backend.usuarios.infraestrutura;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * As exclusões são {@code DELETE} direto, e não os derivados do Spring Data, que carregam cada
 * linha para apagá-la uma a uma.
 */
public interface TokenDeRenovacaoSpringDataRepository extends JpaRepository<TokenDeRenovacaoJpaEntity, String> {

    @Modifying
    @Query("""
        UPDATE TokenDeRenovacaoJpaEntity t SET t.substituidoEm = :instante
        WHERE t.hash = :hash AND t.substituidoEm IS NULL
        """)
    int marcarSubstituido(@Param("hash") String hash, @Param("instante") LocalDateTime instante);

    @Modifying
    @Query("DELETE FROM TokenDeRenovacaoJpaEntity t WHERE t.sessao = :sessao")
    int excluirSessao(@Param("sessao") UUID sessao);

    @Modifying
    @Query("DELETE FROM TokenDeRenovacaoJpaEntity t WHERE t.usuarioId = :usuarioId")
    int excluirDoUsuario(@Param("usuarioId") Long usuarioId);

    @Modifying
    @Query("DELETE FROM TokenDeRenovacaoJpaEntity t WHERE t.usuarioId = :usuarioId AND t.expiraEm <= :agora")
    int excluirVencidos(@Param("usuarioId") Long usuarioId, @Param("agora") LocalDateTime agora);
}
