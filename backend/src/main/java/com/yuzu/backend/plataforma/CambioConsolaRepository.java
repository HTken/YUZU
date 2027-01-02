package com.yuzu.backend.plataforma;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CambioConsolaRepository extends JpaRepository<CambioConsola, Long> {

    List<CambioConsola> findTop30ByRestauranteIdOrderByIdDesc(Long restauranteId);
}
