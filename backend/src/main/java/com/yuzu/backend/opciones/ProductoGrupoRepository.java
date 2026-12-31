package com.yuzu.backend.opciones;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductoGrupoRepository extends JpaRepository<ProductoGrupo, ProductoGrupo.Clave> {

    List<ProductoGrupo> findByRestauranteId(Long restauranteId);

    List<ProductoGrupo> findByRestauranteIdAndProductoId(Long restauranteId, Long productoId);

    List<ProductoGrupo> findByRestauranteIdAndGrupoId(Long restauranteId, Long grupoId);
}
