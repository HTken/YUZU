package com.yuzu.backend.inventario;

import java.math.BigDecimal;

/** Lo que cuesta una unidad del insumo, según su última entrada con precio. */
public record CostoInsumoDto(Long insumoId, BigDecimal costoUnitario) {
}
