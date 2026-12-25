package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.util.List;

/** El detalle de una compra: lo que llegó y sus pagos. Fechas y horas en UTC (registradaEn, registradoEn). */
public record CompraDto(CompraResumenDto compra, String nota, List<LineaDto> lineas, List<PagoDto> pagos,
                        String registradaPor, String registradaEn, String anuladaPor, String anuladaEn,
                        String motivoAnulacion, BigDecimal subtotal, BigDecimal descuento, String igvModo,
                        BigDecimal igv) {

    public record LineaDto(Long insumoId, String insumo, String unidad, BigDecimal cantidad, BigDecimal costoTotal,
                           BigDecimal costoUnitario) {
    }

    public record PagoDto(Long id, BigDecimal monto, String metodo, boolean deCaja, String nota, String registradoPor,
                          String registradoEn, boolean anulado, String anuladoPor, String anuladoEn) {
    }
}
