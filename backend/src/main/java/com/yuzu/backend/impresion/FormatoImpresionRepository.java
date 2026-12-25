package com.yuzu.backend.impresion;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FormatoImpresionRepository extends JpaRepository<FormatoImpresion, Long> {

    Optional<FormatoImpresion> findByRestauranteIdAndDocumento(Long restauranteId, String documento);
}
