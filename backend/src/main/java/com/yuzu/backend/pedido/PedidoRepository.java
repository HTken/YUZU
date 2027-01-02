package com.yuzu.backend.pedido;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Todos los métodos reciben el restaurante: nunca se busca un pedido "a secas". */
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    Optional<Pedido> findByIdAndRestauranteId(Long id, Long restauranteId);

    Optional<Pedido> findByRestauranteIdAndMesaIdAndEstado(Long restauranteId, Long mesaId, String estado);

    List<Pedido> findByRestauranteIdAndEstado(Long restauranteId, String estado);

    boolean existsByRestauranteIdAndMesaIdAndEstado(Long restauranteId, Long mesaId, String estado);

    long countByRestauranteIdAndEstado(Long restauranteId, String estado);

    List<Pedido> findByRestauranteIdAndIdIn(Long restauranteId, Collection<Long> ids);

    /**
     * Las cuentas de un turno de caja que están en un estado (PAGADO: las que suman; ANULADO: las cobradas y luego
     * anuladas), en el orden en que se cobraron. Una cuenta anulada sin cobrarse no tiene turno.
     */
    List<Pedido> findByRestauranteIdAndTurnoIdAndEstadoOrderByNumeroTicketAsc(
            Long restauranteId, Long turnoId, String estado);

    /** Las ventas cobradas (aunque luego se anularan) en un periodo, para la pantalla de comprobantes. */
    @Query("select p from Pedido p where p.restauranteId = :restauranteId and p.numeroTicket is not null "
            + "and p.cerradoEn >= :desde and p.cerradoEn < :hasta")
    List<Pedido> ventasDelPeriodo(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDateTime desde,
                                  @Param("hasta") LocalDateTime hasta);

    /** Último número de ticket usado por el restaurante (0 si todavía no hay ninguno). */
    @Query("select coalesce(max(p.numeroTicket), 0) from Pedido p where p.restauranteId = :restauranteId")
    int ultimoTicket(@Param("restauranteId") Long restauranteId);

    /**
     * El tablero de pedidos para llevar y delivery: los que faltan entregar (cobrados o no, de cualquier día) y los
     * entregados desde esa hora (UTC). Los anulados no salen. Del más antiguo al más nuevo.
     */
    @Query("""
            select p from Pedido p
            where p.restauranteId = :restauranteId
              and p.tipo <> 'MESA'
              and p.estado in ('ABIERTO', 'PAGADO')
              and (p.etapa <> 'ENTREGADO' or p.entregadoEn >= :desde)
            order by p.abiertoEn asc
            """)
    List<Pedido> sinMesaDelTablero(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDateTime desde);

    /**
     * La cuenta, bloqueada hasta que termine la operación. Se usa para cobrar y para modificar la cuenta,
     * de modo que nadie agregue un producto mientras se cobra, ni se cobre dos veces.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id and p.restauranteId = :restauranteId")
    Optional<Pedido> bloquearPorId(@Param("id") Long id, @Param("restauranteId") Long restauranteId);
}
