package com.yuzu.backend.inventario;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Cuánto cuesta un insumo hoy. Manda lo más nuevo: lo escrito en su ficha o la última compra o entrada con precio. */
final class ReglasCosto {

    static final String FICHA = "FICHA";
    static final String COMPRA = "COMPRA";

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /**
     * @param cantidad y total: la compra de la que sale el costo (10 unidades, S/ 160)
     * @param unitario lo que se paga por una unidad
     * @param real     lo que cuesta una unidad que sí se aprovecha (con 5 % de merma, 16 pasa a 16.84)
     */
    record Vigente(BigDecimal cantidad, BigDecimal total, String origen, BigDecimal unitario, BigDecimal real) {
    }

    private ReglasCosto() {
    }

    /** @param entrada la última entrada con precio, o null si no hay */
    static Vigente vigente(Insumo insumo, MovimientoInsumo entrada) {
        boolean ficha = insumo.getPresentacionCantidad() != null && insumo.getPresentacionCosto() != null
                && insumo.getCostoEn() != null;
        if (ficha && (entrada == null || !entrada.getCreadoEn().isAfter(insumo.getCostoEn()))) {
            return calcular(insumo.getPresentacionCantidad(), insumo.getPresentacionCosto(), FICHA,
                    insumo.getMermaPct());
        }
        return entrada == null ? null
                : calcular(entrada.getCantidad(), entrada.getCostoTotal(), COMPRA, insumo.getMermaPct());
    }

    private static Vigente calcular(BigDecimal cantidad, BigDecimal total, String origen, BigDecimal mermaPct) {
        BigDecimal aprovechable = CIEN.subtract(mermaPct == null ? BigDecimal.ZERO : mermaPct);
        return new Vigente(cantidad, total, origen,
                total.divide(cantidad, 6, RoundingMode.HALF_UP),
                total.multiply(CIEN).divide(cantidad.multiply(aprovechable), 6, RoundingMode.HALF_UP));
    }
}
