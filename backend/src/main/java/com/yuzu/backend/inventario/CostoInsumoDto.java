package com.yuzu.backend.inventario;

import java.math.BigDecimal;

/** Lo que cuesta una unidad del insumo: lo que se paga (costoUnitario) y contando la merma (costoReal). */
public record CostoInsumoDto(Long insumoId, BigDecimal costoUnitario, BigDecimal costoReal, BigDecimal mermaPct) {
}
