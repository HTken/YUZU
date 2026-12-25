package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Las filas que leen de la base los informes de detalle. Fechas en UTC. */
public final class FilasDetalle {

    private FilasDetalle() {
    }

    /** Una cuenta cobrada, con lo que hace falta para los informes por canal, mozo, propinas y descuentos. */
    public record Cuenta(Long id, Integer ticket, LocalDateTime cobradoEn, String tipo, String mozo, Long mesaId,
                         Integer numeroOrden, BigDecimal total, BigDecimal descuento, BigDecimal propina,
                         String propinaMetodo, String descuentoTipo, BigDecimal descuentoValor, String descuentoMotivo,
                         String descuentoPor, Integer puntosCanjeados) {
    }

    /** Un plato con descuento de una cuenta cobrada. */
    public record PlatoConDescuento(Long pedidoId, String nombre, String motivo, String por) {
    }

    /** Una cuenta anulada. cobrada: ya tenía ticket (se cobró y luego se anuló). */
    public record Anulada(Long id, Integer ticket, LocalDateTime cuando, String tipo, String mozo, Long mesaId,
                          Integer numeroOrden, BigDecimal totalCobrado, String anuladaPor, String motivo) {
        public boolean cobrada() {
            return ticket != null;
        }
    }

    /** El precio de la entrada más reciente de un insumo: cuánto costó y cuánto entró. */
    public record Costo(Long insumoId, BigDecimal costoTotal, BigDecimal cantidad) {
    }

    /** Un movimiento de inventario, para el kardex. */
    public record Movimiento(LocalDateTime cuando, Long insumoId, String tipo, BigDecimal cantidad,
                             BigDecimal stockResultante, BigDecimal costo, String nota, String por) {
    }
}
