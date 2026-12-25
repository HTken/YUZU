package com.yuzu.backend.impresion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AreaPreparacionRepository extends JpaRepository<AreaPreparacion, Long> {

    List<AreaPreparacion> findByRestauranteIdOrderByIdAsc(Long restauranteId);

    Optional<AreaPreparacion> findByIdAndRestauranteId(Long id, Long restauranteId);
}
