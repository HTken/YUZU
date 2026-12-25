package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Registrar una compra. condicion CONTADO: se paga al registrarla (metodoPago y, si es en efectivo, deCaja); CREDITO:
 * se paga después, hasta venceEn. Fechas como 2026-12-11. El costoTotal de cada línea es su importe en el comprobante;
 * igvModo (INCLUIDO, SUMADO o EXONERADO) y descuento se aplican sobre la suma.
 */
public record CompraRequest(Long proveedorId, LocalDate fecha, String tipoComprobante, String numeroComprobante,
                            String condicion, LocalDate venceEn, List<LineaRequest> lineas, String metodoPago,
                            Boolean deCaja, String nota, BigDecimal descuento, String igvModo,
                            Boolean actualizaPrecio) {

    public record LineaRequest(Long insumoId, BigDecimal cantidad, BigDecimal costoTotal) {
    }
}
