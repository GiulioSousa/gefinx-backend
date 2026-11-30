package com.gefinx.backend.planejamento.infraestrutura;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DizimoSpringDataRepository extends JpaRepository<DizimoJpaEntity, Long> {
}
