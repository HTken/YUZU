package com.yuzu.backend.impresion;

import java.math.BigDecimal;

public record LineaPrecuenta(
        int cantidad,
        String nombre,
        String nota,
        BigDecimal precioUnitario,
        BigDecimal importe,
        BigDecimal descuento) {
}
