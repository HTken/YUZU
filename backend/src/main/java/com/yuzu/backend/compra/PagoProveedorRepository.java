package com.yuzu.backend.compra;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoProveedorRepository extends JpaRepository<PagoProveedor, Long> {

    List<PagoProveedor> findByRestauranteIdAndCompraIdOrderByIdAsc(Long restauranteId, Long compraId);

    /** Los pagos vigentes de varias compras (para saber qué día quedó pagada cada una). */
    List<PagoProveedor> findByRestauranteIdAndCompraIdInAndAnuladoFalse(Long restauranteId, Collection<Long> compraIds);

    Optional<PagoProveedor> findByIdAndRestauranteIdAndCompraId(Long id, Long restauranteId, Long compraId);
}
