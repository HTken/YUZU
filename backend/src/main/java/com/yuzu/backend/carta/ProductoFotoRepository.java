package com.yuzu.backend.carta;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductoFotoRepository extends JpaRepository<ProductoFoto, Long> {

    /** De qué producto es cada foto (sin traer las fotos en sí, que pesan). */
    interface ClaveDeFoto {
        Long getProductoId();

        String getClave();
    }

    @Query("select f.productoId as productoId, f.clave as clave from ProductoFoto f where f.restauranteId = :restauranteId")
    List<ClaveDeFoto> clavesDe(@Param("restauranteId") Long restauranteId);

    @Query("select f.clave from ProductoFoto f where f.restauranteId = :restauranteId and f.productoId = :productoId")
    Optional<String> claveDe(@Param("restauranteId") Long restauranteId, @Param("productoId") Long productoId);

    Optional<ProductoFoto> findByRestauranteIdAndProductoId(Long restauranteId, Long productoId);

    Optional<ProductoFoto> findByClave(String clave);
}
