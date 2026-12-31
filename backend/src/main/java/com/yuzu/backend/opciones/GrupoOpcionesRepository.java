package com.yuzu.backend.opciones;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GrupoOpcionesRepository extends JpaRepository<GrupoOpciones, Long> {

    List<GrupoOpciones> findByRestauranteIdOrderByIdAsc(Long restauranteId);

    Optional<GrupoOpciones> findByIdAndRestauranteId(Long id, Long restauranteId);

    boolean existsByRestauranteIdAndNombreIgnoreCase(Long restauranteId, String nombre);

    boolean existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(Long restauranteId, String nombre, Long id);
}
