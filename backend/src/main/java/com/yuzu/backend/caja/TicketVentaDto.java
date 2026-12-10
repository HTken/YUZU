package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.negocio.NegocioDto;

/**
 * Todo lo que lleva el ticket de una venta cobrada, listo para imprimir.
 *
 * subtotal = la suma de los importes de las líneas (sin descuentos); descuentos = todo lo descontado (platos +
 * cuenta); total = lo cobrado. La propina va aparte del total, con su método (null si no hubo).
 */
public record TicketVentaDto(
        NegocioDto negocio,
        Integer ticket,
        String mesa,
        String mozo,
        String cobradoPor,
        String cobradoEn,
        List<LineaTicketDto> lineas,
        BigDecimal subtotal,
        BigDecimal descuentos,
        BigDecimal total,
        List<PagoDto> pagos,
        BigDecimal propina,
        String propinaMetodo) {
}
