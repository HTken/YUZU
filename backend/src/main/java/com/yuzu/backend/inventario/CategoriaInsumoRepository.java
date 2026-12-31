package com.yuzu.backend.inventario;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoriaInsumoRepository extends JpaRepository<CategoriaInsumo, Long> {

    List<CategoriaInsumo> findByRestauranteIdOrderByNombreAsc(Long restauranteId);

    Optional<CategoriaInsumo> findByIdAndRestauranteId(Long id, Long restauranteId);

    boolean existsByRestauranteIdAndNombreIgnoreCase(Long restauranteId, String nombre);

    boolean existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(Long restauranteId, String nombre, Long id);
}
