package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.opciones.OpcionElegida;

public record LineaPrecuenta(
        int cantidad,
        String nombre,
        String nota,
        BigDecimal precioUnitario,
        BigDecimal importe,
        BigDecimal descuento,
        /** Toppings y opciones (null en las precuentas de antes). */
        List<OpcionElegida> opciones) {
}
