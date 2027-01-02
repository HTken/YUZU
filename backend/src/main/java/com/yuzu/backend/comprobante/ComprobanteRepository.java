package com.yuzu.backend.comprobante;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    /** El último número usado de una serie (0 si todavía no hay ninguno). */
    @Query("select coalesce(max(c.numero), 0) from Comprobante c where c.restauranteId = :restauranteId and c.serie = :serie")
    int ultimoNumero(@Param("restauranteId") Long restauranteId, @Param("serie") String serie);

    List<Comprobante> findByRestauranteIdAndPedidoId(Long restauranteId, Long pedidoId);

    List<Comprobante> findByRestauranteIdAndPedidoIdIn(Long restauranteId, Collection<Long> pedidoIds);

    Optional<Comprobante> findByIdAndRestauranteId(Long id, Long restauranteId);

    List<Comprobante> findByRestauranteIdAndIdIn(Long restauranteId, Collection<Long> ids);

    List<Comprobante> findByRestauranteIdAndTipoAndEmitidoEnGreaterThanEqualAndEmitidoEnLessThan(
            Long restauranteId, String tipo, LocalDateTime desde, LocalDateTime hasta);

    /** Los últimos datos usados para un DNI o RUC, para no volver a escribirlos. */
    Optional<Comprobante> findFirstByRestauranteIdAndClienteDocumentoAndClienteNombreNotNullOrderByIdDesc(
            Long restauranteId, String clienteDocumento);
}
