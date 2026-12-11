package com.yuzu.backend.compra;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface CompraRepository extends JpaRepository<Compra, Long> {

    Optional<Compra> findByIdAndRestauranteId(Long id, Long restauranteId);

    /** Bloqueada: dos pagos a la vez no pueden dejarla pagando de más. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Compra c where c.id = :id and c.restauranteId = :restauranteId")
    Optional<Compra> bloquearPorId(@Param("id") Long id, @Param("restauranteId") Long restauranteId);

    /** Las compras entre dos días (incluidos), de la más nueva a la más vieja. */
    @Query("""
            select c from Compra c
            where c.restauranteId = :restauranteId and c.fecha >= :desde and c.fecha <= :hasta
            order by c.fecha desc, c.id desc""")
    List<Compra> entre(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDate desde,
                       @Param("hasta") LocalDate hasta);

    /** Las que todavía se deben (de cualquier fecha). */
    @Query("""
            select c from Compra c
            where c.restauranteId = :restauranteId and c.estado = 'REGISTRADA' and c.pagado < c.total
            order by c.fecha desc, c.id desc""")
    List<Compra> conSaldo(@Param("restauranteId") Long restauranteId);

    List<Compra> findTop50ByRestauranteIdAndProveedorIdOrderByFechaDescIdDesc(Long restauranteId, Long proveedorId);

    List<Compra> findByRestauranteIdAndEstado(Long restauranteId, String estado);

    boolean existsByRestauranteIdAndProveedorIdAndTipoComprobanteAndNumeroComprobante(
            Long restauranteId, Long proveedorId, String tipoComprobante, String numeroComprobante);
}
