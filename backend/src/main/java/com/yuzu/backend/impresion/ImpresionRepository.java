package com.yuzu.backend.impresion;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImpresionRepository extends JpaRepository<Impresion, Long> {

    Optional<Impresion> findByIdAndRestauranteId(Long id, Long restauranteId);

    List<Impresion> findByRestauranteIdAndPedidoIdOrderByIdAsc(Long restauranteId, Long pedidoId);

    List<Impresion> findByRestauranteIdAndPedidoIdInAndTipoAndCopiaFalse(Long restauranteId, List<Long> pedidoIds,
                                                                        String tipo);

    List<Impresion> findByRestauranteIdAndTomadaEnIsNullAndCreadoEnAfterOrderByIdAsc(Long restauranteId,
                                                                                    LocalDateTime desde);

    /** La marca como sacada solo si nadie la sacó antes: así no sale dos veces aunque haya dos equipos. */
    @Modifying
    @Query("update Impresion i set i.tomadaEn = :ahora where i.id = :id and i.restauranteId = :restauranteId "
            + "and i.tomadaEn is null")
    int tomar(@Param("id") Long id, @Param("restauranteId") Long restauranteId, @Param("ahora") LocalDateTime ahora);

    /** Al juntar dos cuentas, sus comandas pasan con los platos. */
    @Modifying
    @Query("update Impresion i set i.pedidoId = :hacia where i.pedidoId = :desde and i.restauranteId = :restauranteId")
    void moverDeCuenta(@Param("restauranteId") Long restauranteId, @Param("desde") Long desde,
                       @Param("hacia") Long hacia);
}
