package com.gefinx.backend.planejamento.infraestrutura;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface PagamentoDoDizimoSpringDataRepository extends JpaRepository<PagamentoDoDizimoJpaEntity, Long> {

    List<PagamentoDoDizimoJpaEntity> findByUsuarioId(Long usuarioId);

    @Query("SELECT p.transacaoId FROM PagamentoDoDizimoJpaEntity p "
        + "WHERE p.usuarioId = :usuarioId AND p.transacaoId IN :transacaoIds")
    List<Long> buscarPagamentosEntre(Long usuarioId, Collection<Long> transacaoIds);
}
