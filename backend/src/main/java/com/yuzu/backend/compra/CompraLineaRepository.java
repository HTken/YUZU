package com.yuzu.backend.compra;

import org.springframework.data.domain.Pageable;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompraLineaRepository extends JpaRepository<CompraLinea, Long> {

    List<CompraLinea> findByRestauranteIdAndCompraIdOrderByIdAsc(Long restauranteId, Long compraId);

    List<CompraLinea> findByRestauranteIdAndCompraIdIn(Long restauranteId, Collection<Long> compraIds);

    /** El último precio de cada insumo: sus líneas de compras vigentes, de la compra más nueva a la más vieja. */
    @Query("""
            select l, c from CompraLinea l, Compra c
            where c.id = l.compraId and c.restauranteId = :restauranteId and l.restauranteId = :restauranteId
              and c.estado = 'REGISTRADA' and c.actualizaPrecio = true
            order by c.fecha desc, c.id desc""")
    List<Object[]> lineasConCompra(@Param("restauranteId") Long restauranteId);

    /** Las compras vigentes que trajeron un insumo, de la más nueva a la más vieja. */
    @Query("""
            select c from CompraLinea l, Compra c
            where c.id = l.compraId and c.restauranteId = :restauranteId and l.restauranteId = :restauranteId
              and l.insumoId = :insumoId and c.estado = 'REGISTRADA'
            order by c.fecha desc, c.id desc""")
    List<Compra> comprasDeInsumo(@Param("restauranteId") Long restauranteId, @Param("insumoId") Long insumoId,
                                 Pageable pagina);
}
