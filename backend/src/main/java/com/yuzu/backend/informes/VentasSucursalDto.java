package com.yuzu.backend.informes;

import java.math.BigDecimal;

/** Lo vendido por una sucursal en el informe de todas las sucursales (Mejora 12). parte: % del total del grupo. */
public record VentasSucursalDto(
        Long restauranteId,
        String nombre,
        int ventas,
        BigDecimal total,
        BigDecimal ticketPromedio,
        BigDecimal descuentos,
        BigDecimal propinas,
        BigDecimal parte) {
}
