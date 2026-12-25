package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import com.yuzu.backend.caja.Turno;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Las consultas de los informes. Cada una recibe el restaurante y lo filtra: un informe nunca mezcla
 * datos de dos restaurantes. Las fechas son el rango en UTC ya convertido (ver PeriodoInforme).
 * Solo cuentan las cuentas cobradas (PAGADO), por el momento en que se cobraron. Una venta que se cobró y luego
 * se anuló (ANULADO con número de ticket) ya no es venta: no suma en nada y se cuenta aparte.
 */
@Repository
public class InformesRepositorio {

    private static final String PAGADO = "PAGADO";
    private static final String ANULADO = "ANULADO";

    @PersistenceContext
    private EntityManager em;

    /** Cada cuenta cobrada en el periodo: cuándo y cuánto. */
    public List<VentaFila> ventas(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.VentaFila(p.cerradoEn, p.totalCobrado)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                """, VentaFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /**
     * Lo descontado y las propinas de las cuentas cobradas en el periodo. Las ventas anuladas no cuentan (igual que en
     * el total). Lo descontado ya está restado del total; las propinas van aparte del total.
     */
    public ExtrasFila extras(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.ExtrasFila(sum(p.descuentoTotal), sum(p.propina))
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                """, ExtrasFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getSingleResult();
    }

    /** Cuántas cuentas se anularon en el periodo sin haberse cobrado (no llegaron a tener número de ticket). */
    public long cuentasAnuladas(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select count(p)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.numeroTicket is null
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                """, Long.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getSingleResult();
    }

    /** Cuántas ventas ya cobradas se anularon en el periodo (por el momento en que se anularon). */
    public long ventasAnuladas(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select count(p)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.numeroTicket is not null
                  and p.anuladoCobroEn >= :desde and p.anuladoCobroEn < :hasta
                """, Long.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getSingleResult();
    }

    /** Lo cobrado con cada método de pago, de las cuentas cobradas en el periodo. */
    public List<MetodoFila> metodos(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.MetodoFila(g.metodo, sum(g.monto), count(distinct g.pedidoId))
                from PagoPedido g
                join Pedido p on p.id = g.pedidoId and p.restauranteId = g.restauranteId
                where g.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                group by g.metodo
                """, MetodoFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /** Lo vendido de cada producto en las cuentas cobradas del periodo, sin contar los platos anulados. */
    public List<ProductoFila> productos(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.ProductoFila(
                    pr.id, pr.nombre, c.nombre, sum(i.cantidad), sum(i.precioUnitario * i.cantidad))
                from PedidoItem i
                join Pedido p on p.id = i.pedidoId and p.restauranteId = i.restauranteId
                join Producto pr on pr.id = i.productoId and pr.restauranteId = i.restauranteId
                left join Categoria c on c.id = pr.categoriaId and c.restauranteId = pr.restauranteId
                where i.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                  and i.estado <> :anulado
                group by pr.id, pr.nombre, c.nombre
                """, ProductoFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("anulado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /**
     * Los movimientos de inventario del periodo, sumados por insumo y por tipo. Los de una compra a proveedor que se
     * anuló no cuentan (ni la entrada ni su reversa): esa compra no existió para el informe.
     */
    public List<MovimientoFila> movimientos(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.MovimientoFila(
                    m.insumoId, m.tipo, sum(m.cantidad), sum(m.faltante), sum(m.costoTotal))
                from MovimientoInsumo m
                where m.restauranteId = :restauranteId
                  and m.creadoEn >= :desde and m.creadoEn < :hasta
                  and (m.compraId is null or m.compraId not in (
                      select c.id from Compra c where c.restauranteId = :restauranteId and c.estado = 'ANULADA'))
                group by m.insumoId, m.tipo
                """, MovimientoFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    // ------------------------------------------------------------------ informes de detalle

    /** Cada cuenta cobrada del periodo, de la más antigua a la más nueva. */
    public List<FilasDetalle.Cuenta> cuentasCobradas(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$Cuenta(
                    p.id, p.numeroTicket, p.cerradoEn, p.tipo, p.mozo, p.mesaId, p.numeroOrden, p.totalCobrado,
                    p.descuentoTotal, p.propina, p.propinaMetodo, p.descuentoTipo, p.descuentoValor,
                    p.descuentoMotivo, p.descuentoPor, p.puntosCanjeados)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                order by p.cerradoEn, p.id
                """, FilasDetalle.Cuenta.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /** Los platos con descuento de las cuentas cobradas del periodo. */
    public List<FilasDetalle.PlatoConDescuento> platosConDescuento(Long restauranteId, LocalDateTime desde,
                                                                   LocalDateTime hasta) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$PlatoConDescuento(
                    i.pedidoId, i.nombre, i.descuentoMotivo, i.descuentoPor)
                from PedidoItem i
                join Pedido p on p.id = i.pedidoId and p.restauranteId = i.restauranteId
                where i.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                  and i.descuentoTipo is not null
                  and i.estado <> :anulado
                order by i.id
                """, FilasDetalle.PlatoConDescuento.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", PAGADO)
                .setParameter("anulado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /** Las cuentas anuladas en el periodo: las que no se cobraron y las ventas que se anularon después. */
    public List<FilasDetalle.Anulada> anuladas(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        List<FilasDetalle.Anulada> lista = new ArrayList<>(em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$Anulada(
                    p.id, p.numeroTicket, p.cerradoEn, p.tipo, p.mozo, p.mesaId, p.numeroOrden, p.totalCobrado,
                    p.anuladoPor, p.motivoAnulacion)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.numeroTicket is null
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                """, FilasDetalle.Anulada.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList());
        lista.addAll(em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$Anulada(
                    p.id, p.numeroTicket, p.anuladoCobroEn, p.tipo, p.mozo, p.mesaId, p.numeroOrden, p.totalCobrado,
                    p.anuladoCobroPor, p.motivoAnulacion)
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.numeroTicket is not null
                  and p.anuladoCobroEn >= :desde and p.anuladoCobroEn < :hasta
                """, FilasDetalle.Anulada.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList());
        return lista;
    }

    /**
     * Lo que había en cada cuenta sin cobrar cuando se anuló (precio por cantidad). No cuentan los platos anulados antes,
     * uno por uno; sí los que se anularon junto con la cuenta.
     */
    public Map<Long, BigDecimal> montoSinCobrar(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        Map<Long, BigDecimal> montos = new HashMap<>();
        em.createQuery("""
                select i.pedidoId, sum(i.precioUnitario * i.cantidad)
                from PedidoItem i
                join Pedido p on p.id = i.pedidoId and p.restauranteId = i.restauranteId
                where i.restauranteId = :restauranteId
                  and p.estado = :estado
                  and p.numeroTicket is null
                  and p.cerradoEn >= :desde and p.cerradoEn < :hasta
                  and (i.estado <> :estado or i.anuladoEn = p.cerradoEn)
                group by i.pedidoId
                """, Object[].class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("estado", ANULADO)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList()
                .forEach(fila -> montos.put((Long) fila[0], (BigDecimal) fila[1]));
        return montos;
    }

    /** El nombre de cada mesa del restaurante, también las desactivadas. */
    public Map<Long, String> nombresDeMesas(Long restauranteId) {
        Map<Long, String> nombres = new HashMap<>();
        em.createQuery("select m.id, m.nombre from Mesa m where m.restauranteId = :restauranteId", Object[].class)
                .setParameter("restauranteId", restauranteId)
                .getResultList()
                .forEach(fila -> nombres.put((Long) fila[0], (String) fila[1]));
        return nombres;
    }

    /** Las líneas de todas las recetas: producto → (insumo → cantidad por plato). */
    public Map<Long, Map<Long, BigDecimal>> recetas(Long restauranteId) {
        Map<Long, Map<Long, BigDecimal>> recetas = new HashMap<>();
        em.createQuery("""
                select r.productoId, r.insumoId, r.cantidad from RecetaLinea r
                where r.restauranteId = :restauranteId
                """, Object[].class)
                .setParameter("restauranteId", restauranteId)
                .getResultList()
                .forEach(f -> recetas.computeIfAbsent((Long) f[0], id -> new HashMap<>())
                        .put((Long) f[1], (BigDecimal) f[2]));
        return recetas;
    }

    /** La última entrada con precio de cada insumo (no cuentan las compras anuladas ni las que no actualizan precios). */
    public List<FilasDetalle.Costo> ultimosCostos(Long restauranteId) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$Costo(m.insumoId, m.costoTotal, m.cantidad)
                from MovimientoInsumo m
                where m.restauranteId = :restauranteId
                  and m.id in (
                      select max(e.id) from MovimientoInsumo e
                      where e.restauranteId = :restauranteId
                        and e.tipo = 'ENTRADA' and e.costoTotal > 0 and e.cantidad > 0
                        and (e.compraId is null or e.compraId not in (
                            select c.id from Compra c where c.restauranteId = :restauranteId
                              and (c.estado = 'ANULADA' or c.actualizaPrecio = false)))
                      group by e.insumoId)
                """, FilasDetalle.Costo.class)
                .setParameter("restauranteId", restauranteId)
                .getResultList();
    }

    /** Los movimientos de inventario del periodo, del más nuevo al más antiguo, hasta el máximo pedido. */
    public List<FilasDetalle.Movimiento> kardex(Long restauranteId, LocalDateTime desde, LocalDateTime hasta,
                                                int maximo) {
        return em.createQuery("""
                select new com.yuzu.backend.informes.FilasDetalle$Movimiento(
                    m.creadoEn, m.insumoId, m.tipo, m.cantidad, m.stockResultante, m.costoTotal, m.nota, m.registradoPor)
                from MovimientoInsumo m
                where m.restauranteId = :restauranteId
                  and m.creadoEn >= :desde and m.creadoEn < :hasta
                order by m.creadoEn desc, m.id desc
                """, FilasDetalle.Movimiento.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .setMaxResults(maximo)
                .getResultList();
    }

    /** Los turnos de caja cerrados en el periodo, del más nuevo al más antiguo. */
    public List<Turno> turnosCerrados(Long restauranteId, LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("""
                select t from Turno t
                where t.restauranteId = :restauranteId
                  and t.estado = 'CERRADA'
                  and t.cerradaEn >= :desde and t.cerradaEn < :hasta
                order by t.cerradaEn desc
                """, Turno.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }
}
