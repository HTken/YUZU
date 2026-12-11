package com.yuzu.backend.plan;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface PlanRepository extends JpaRepository<Plan, Long> {

    Optional<Plan> findByCodigo(String codigo);

    /** Para cambiar un plan sin que otro cambio al mismo tiempo se pise. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Plan p where p.id = :id")
    Optional<Plan> bloquearPorId(@Param("id") Long id);
}
