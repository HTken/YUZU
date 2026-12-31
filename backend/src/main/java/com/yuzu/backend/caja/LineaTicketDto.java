package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.opciones.OpcionElegida;

/**
 * Una línea del ticket: lo que se pidió, a qué precio y cuánto suma (importe = precio por cantidad, sin descuento).
 * descuento = lo que se le quitó a ese plato (0 si no tiene). Los platos anulados no salen.
 */
public record LineaTicketDto(String nombre, int cantidad, BigDecimal precioUnitario, BigDecimal importe, String nota,
                             BigDecimal descuento, List<OpcionElegida> opciones) {
}
