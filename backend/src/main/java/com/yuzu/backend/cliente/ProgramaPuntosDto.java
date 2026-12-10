package com.yuzu.backend.cliente;

import java.math.BigDecimal;

/** Cómo funcionan los puntos: cuántos soles para ganar 1 punto y cuánto vale 1 punto al canjearlo. */
public record ProgramaPuntosDto(boolean activo, BigDecimal solesPorPunto, BigDecimal valorPunto) {

    public static final BigDecimal SOLES_POR_DEFECTO = new BigDecimal("10.00");
    public static final BigDecimal VALOR_POR_DEFECTO = new BigDecimal("0.10");

    /** El programa de un restaurante que todavía no lo configuró. */
    public static ProgramaPuntosDto porDefecto() {
        return new ProgramaPuntosDto(true, SOLES_POR_DEFECTO, VALOR_POR_DEFECTO);
    }
}
