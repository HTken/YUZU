package com.yuzu.backend.compra;

import java.math.BigDecimal;

/**
 * Un proveedor con lo que se le debe. deuda: la suma de lo que falta pagar de sus compras; vencido: de eso, lo que ya
 * pasó su fecha. ultimaCompra: el día de su compra más reciente (2026-12-11), o null.
 */
public record ProveedorDto(Long id, String nombre, String ruc, String contacto, String telefono, String correo,
                           String direccion, Integer diasCredito, String notas, boolean activo, BigDecimal deuda,
                           BigDecimal vencido, long compras, String ultimaCompra, String rubro) {
}
