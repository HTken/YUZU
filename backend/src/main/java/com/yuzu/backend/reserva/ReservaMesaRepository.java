package com.yuzu.backend.reserva;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservaMesaRepository extends JpaRepository<ReservaMesa, Long> {

    List<ReservaMesa> findByRestauranteIdAndReservaIdInOrderByOrdenAsc(Long restauranteId, Collection<Long> reservaIds);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from ReservaMesa rm where rm.restauranteId = :restauranteId and rm.reservaId = :reservaId")
    int borrarDeLaReserva(@Param("restauranteId") Long restauranteId, @Param("reservaId") Long reservaId);
}
