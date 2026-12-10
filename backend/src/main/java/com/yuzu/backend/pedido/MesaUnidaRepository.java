package com.yuzu.backend.pedido;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todos los métodos reciben el restaurante: nunca se busca una mesa unida "a secas". */
public interface MesaUnidaRepository extends JpaRepository<MesaUnida, Long> {

    List<MesaUnida> findByRestauranteIdAndPedidoIdOrderByIdAsc(Long restauranteId, Long pedidoId);

    List<MesaUnida> findByRestauranteIdAndPedidoIdIn(Long restauranteId, Collection<Long> pedidoIds);

    /** La cuenta a la que está unida esa mesa, si lo está. */
    Optional<MesaUnida> findByRestauranteIdAndMesaId(Long restauranteId, Long mesaId);

    boolean existsByRestauranteIdAndMesaId(Long restauranteId, Long mesaId);

    long countByRestauranteIdAndPedidoId(Long restauranteId, Long pedidoId);

    /** Al cobrar o anular una cuenta, sus mesas unidas quedan libres. */
    @Modifying
    @Query("delete from MesaUnida m where m.restauranteId = :restauranteId and m.pedidoId = :pedidoId")
    int liberarDeLaCuenta(@Param("restauranteId") Long restauranteId, @Param("pedidoId") Long pedidoId);
}
