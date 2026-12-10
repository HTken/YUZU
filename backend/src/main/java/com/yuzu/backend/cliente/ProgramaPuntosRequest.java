package com.yuzu.backend.cliente;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** Cambiar el programa de puntos (solo el administrador). */
public record ProgramaPuntosRequest(
        @NotNull(message = "Indica si el programa de puntos está activo")
        Boolean activo,

        @NotNull(message = "Escribe cuántos soles dan 1 punto")
        @Digits(integer = 5, fraction = 2, message = "Los soles por punto pueden tener hasta 2 decimales")
        BigDecimal solesPorPunto,

        @NotNull(message = "Escribe cuánto vale cada punto")
        @Digits(integer = 4, fraction = 2, message = "El valor del punto puede tener hasta 2 decimales")
        BigDecimal valorPunto) {
}
