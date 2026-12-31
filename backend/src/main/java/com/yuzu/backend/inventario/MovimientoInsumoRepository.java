package com.yuzu.backend.inventario;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MovimientoInsumoRepository extends JpaRepository<MovimientoInsumo, Long> {

    List<MovimientoInsumo> findTop30ByRestauranteIdAndInsumoIdOrderByIdDesc(Long restauranteId, Long insumoId);

    boolean existsByRestauranteIdAndInsumoId(Long restauranteId, Long insumoId);

    /** Los movimientos de un tipo que dejó una cuenta (por ejemplo, lo que descontó al cobrarse). */
    List<MovimientoInsumo> findByRestauranteIdAndPedidoIdAndTipo(Long restauranteId, Long pedidoId, String tipo);

    /** Los insumos que ya tienen historial: a esos ya no se les puede cambiar la unidad de medida. */
    @Query("select distinct m.insumoId from MovimientoInsumo m where m.restauranteId = :restauranteId")
    List<Long> insumosConMovimientos(@Param("restauranteId") Long restauranteId);

    /** La última entrada con precio de cada insumo (no cuentan las compras anuladas ni las que no actualizan precios). */
    @Query("""
            select m from MovimientoInsumo m
            where m.restauranteId = :restauranteId
              and m.id in (
                  select max(e.id) from MovimientoInsumo e
                  where e.restauranteId = :restauranteId
                    and e.tipo = 'ENTRADA' and e.costoTotal > 0 and e.cantidad > 0
                    and (e.compraId is null or e.compraId not in (
                        select c.id from Compra c where c.restauranteId = :restauranteId
                          and (c.estado = 'ANULADA' or c.actualizaPrecio = false)))
                  group by e.insumoId)""")
    List<MovimientoInsumo> ultimasEntradasConCosto(@Param("restauranteId") Long restauranteId);
}
