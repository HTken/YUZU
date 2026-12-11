package com.yuzu.backend.compra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoProveedorRepository extends JpaRepository<PagoProveedor, Long> {

    List<PagoProveedor> findByRestauranteIdAndCompraIdOrderByIdAsc(Long restauranteId, Long compraId);

    Optional<PagoProveedor> findByIdAndRestauranteIdAndCompraId(Long id, Long restauranteId, Long compraId);
}
