package com.yuzu.backend.compra;

import java.math.BigDecimal;

/** Lo que costó cada unidad de un insumo en su compra más reciente, para comparar al registrar otra. */
public record UltimoPrecioDto(Long insumoId, BigDecimal costoUnitario, String fecha, String proveedor) {
}
