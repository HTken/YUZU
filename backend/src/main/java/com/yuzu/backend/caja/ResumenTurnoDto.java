package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.util.List;

/**
 * Todo lo que pasó en un turno. El efectivo esperado es lo que debería haber en el cajón:
 * monto inicial + ventas en efectivo + propinas en efectivo + ingresos - egresos. Las ventas anuladas (y sus
 * propinas) no suman en nada de esto.
 *
 * descuentos = todo lo descontado en las ventas del turno (ya está restado de totalVentas). Las propinas van aparte
 * de totalVentas y de porMetodo; propinasPorMetodo dice con qué se pagaron.
 */
public record ResumenTurnoDto(
        TurnoDto turno,
        int ventas,
        BigDecimal totalVentas,
        List<TotalMetodoDto> porMetodo,
        BigDecimal descuentos,
        BigDecimal propinas,
        List<TotalMetodoDto> propinasPorMetodo,
        BigDecimal ingresos,
        BigDecimal egresos,
        BigDecimal efectivoEsperado,
        int cuentasAbiertas,
        List<VentaDto> detalleVentas,
        List<VentaAnuladaDto> ventasAnuladas,
        List<MovimientoDto> movimientos) {
}
