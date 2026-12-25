package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que responden los informes de detalle. Las fechas van en formato 2026-11-18T07:05:12Z (UTC). "sucursal" solo viene
 * en el informe de todas las sucursales; en el de una sola es null.
 */
public final class DetalleDtos {

    private DetalleDtos() {
    }

    // ------------------------------------------------------------------ por canal, por mozo y propinas

    public record Cuentas(String desde, String hasta, List<Canal> canales, List<Mozo> mozos, Propinas propinas) {
    }

    /** canal: MESA, PARA_LLEVAR o DELIVERY. parte: % del total vendido. */
    public record Canal(String canal, int cuentas, BigDecimal total, BigDecimal ticketPromedio, BigDecimal parte) {
    }

    /** El mozo es quien abrió la cuenta. mesas: cuántas de sus cuentas fueron de mesa. */
    public record Mozo(String sucursal, String mozo, int cuentas, int mesas, BigDecimal total,
                       BigDecimal ticketPromedio, BigDecimal propinas) {
    }

    public record Propinas(BigDecimal total, List<PropinaMozo> porMozo, List<MetodoPagoDto> porMetodo,
                           List<Propina> detalle) {
    }

    public record PropinaMozo(String sucursal, String mozo, int cuentas, BigDecimal total) {
    }

    public record Propina(String sucursal, String cuando, Integer ticket, String lugar, String mozo, String metodo,
                          BigDecimal monto) {
    }

    // ------------------------------------------------------------------ descuentos y anuladas

    public record Descuentos(String desde, String hasta, BigDecimal total, int cortesias, List<Descuento> cuentas) {
    }

    /** motivo: el de la cuenta, el de cada plato y el canje de puntos. por: quién los dio. */
    public record Descuento(String sucursal, String cuando, Integer ticket, String lugar, String mozo,
                            BigDecimal descuento, BigDecimal cobrado, String motivo, String por, boolean cortesia) {
    }

    public record Anuladas(String desde, String hasta, int sinCobrar, int cobradas, BigDecimal montoCobradas,
                           List<Anulada> cuentas) {
    }

    /** anuladaPor es null en las cuentas sin cobrar anuladas antes de que se guardara. */
    public record Anulada(String sucursal, String cuando, boolean cobrada, Integer ticket, String lugar, String mozo,
                          BigDecimal monto, String anuladaPor, String motivo) {
    }

    // ------------------------------------------------------------------ margen, kardex y cierres

    /**
     * costo, ganancia y margen solo salen en los productos con receta y con el precio de todos sus insumos (OK). Los
     * totales son solo de esos. estado: OK, SIN_RECETA o SIN_COSTO.
     */
    public record Margen(String desde, String hasta, BigDecimal venta, BigDecimal costo, BigDecimal ganancia,
                         BigDecimal margen, int sinCalcular, List<MargenProducto> productos) {
    }

    public record MargenProducto(String nombre, String categoria, long unidades, BigDecimal venta, BigDecimal costo,
                                 BigDecimal ganancia, BigDecimal margen, String estado) {
    }

    /** recortado: había más movimientos de los que se muestran (salen los más recientes). */
    public record Kardex(String desde, String hasta, boolean recortado, List<Movimiento> movimientos) {
    }

    public record Movimiento(String sucursal, String cuando, String insumo, String unidad, String tipo,
                             BigDecimal cantidad, BigDecimal stock, BigDecimal costo, String nota, String por) {
    }

    public record Cierres(String desde, String hasta, BigDecimal sobrante, BigDecimal faltante, List<Cierre> turnos) {
    }

    public record Cierre(String sucursal, String abiertaEn, String abiertaPor, String cerradaEn, String cerradaPor,
                         BigDecimal montoInicial, BigDecimal ventas, Integer numVentas, BigDecimal propinas,
                         BigDecimal esperado, BigDecimal contado, BigDecimal diferencia, String nota) {
    }
}
