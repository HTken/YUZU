package com.yuzu.backend.soporte;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccesoSoporteRepository extends JpaRepository<AccesoSoporte, Long> {

    Optional<AccesoSoporte> findByCodigoHash(String codigoHash);

    /** Marca el código como usado solo si nadie lo usó antes: devuelve 1 la primera vez y 0 después. */
    @Modifying
    @Query("update AccesoSoporte a set a.entradoEn = :ahora where a.id = :id and a.entradoEn is null")
    int marcarEntrada(@Param("id") Long id, @Param("ahora") LocalDateTime ahora);

    List<AccesoSoporte> findTop50ByEntradoEnIsNotNullOrderByEntradoEnDesc();
}
