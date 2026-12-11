package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.util.List;

/**
 * La pantalla de compras. Las deudas (porPagar, vencido, porVencer7Dias) son de todas las compras, de cualquier fecha;
 * compradoEnPeriodo y compras, solo del periodo elegido.
 */
public record ComprasDto(BigDecimal porPagar, BigDecimal vencido, BigDecimal porVencer7Dias,
                         BigDecimal compradoEnPeriodo, List<CompraResumenDto> compras) {
}
