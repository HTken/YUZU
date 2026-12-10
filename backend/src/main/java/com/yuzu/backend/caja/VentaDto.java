package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.util.List;

/**
 * Una cuenta cobrada dentro del turno. total = lo cobrado (ya con descuentos); descuento = lo que se descontó;
 * propina va aparte del total, con su propio método (null si no hubo propina). Sin pagos = cortesía (total 0).
 */
public record VentaDto(
        Long pedidoId,
        Integer ticket,
        String mesa,
        String mozo,
        String cobradoPor,
        String cobradoEn,
        BigDecimal total,
        List<PagoDto> pagos,
        BigDecimal descuento,
        BigDecimal propina,
        String propinaMetodo) {
}
