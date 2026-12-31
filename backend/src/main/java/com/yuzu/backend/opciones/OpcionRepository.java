package com.yuzu.backend.opciones;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OpcionRepository extends JpaRepository<Opcion, Long> {

    List<Opcion> findByRestauranteIdOrderByOrdenAscIdAsc(Long restauranteId);

    List<Opcion> findByRestauranteIdAndGrupoIdOrderByOrdenAscIdAsc(Long restauranteId, Long grupoId);
}
