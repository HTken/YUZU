package com.yuzu.backend.reserva;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    Optional<Reserva> findByIdAndRestauranteId(Long id, Long restauranteId);

    /** Bloqueada: así dos personas no marcan "Llegó" (ni la cambian) a la vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reserva r where r.id = :id and r.restauranteId = :restauranteId")
    Optional<Reserva> bloquearPorId(@Param("id") Long id, @Param("restauranteId") Long restauranteId);

    /** Las reservas entre dos momentos (desde incluido, hasta no), de la más temprana a la más tarde. */
    @Query("""
            select r from Reserva r
            where r.restauranteId = :restauranteId and r.fechaHora >= :desde and r.fechaHora < :hasta
            order by r.fechaHora asc, r.id asc""")
    List<Reserva> entre(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDateTime desde,
                        @Param("hasta") LocalDateTime hasta);

    /** Las reservas pendientes entre dos momentos (para ver si chocan con otra o si se ven en el mapa). */
    @Query("""
            select r from Reserva r
            where r.restauranteId = :restauranteId and r.estado = 'PENDIENTE'
              and r.fechaHora > :desde and r.fechaHora < :hasta
            order by r.fechaHora asc, r.id asc""")
    List<Reserva> pendientesEntre(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDateTime desde,
                                  @Param("hasta") LocalDateTime hasta);

    /** Las reservas pendientes de una mesa desde un momento (para no desactivar una mesa reservada). */
    @Query("""
            select r from Reserva r, ReservaMesa rm
            where rm.reservaId = r.id and rm.restauranteId = :restauranteId and r.restauranteId = :restauranteId
              and rm.mesaId = :mesaId and r.estado = 'PENDIENTE' and r.fechaHora >= :desde
            order by r.fechaHora asc""")
    List<Reserva> pendientesDeLaMesa(@Param("restauranteId") Long restauranteId, @Param("mesaId") Long mesaId,
                                     @Param("desde") LocalDateTime desde);
}
