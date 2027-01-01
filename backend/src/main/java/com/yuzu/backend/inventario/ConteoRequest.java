package com.yuzu.backend.inventario;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Conteo físico: cuánto hay de verdad de cada insumo que se contó. */
public record ConteoRequest(
        @NotEmpty(message = "Escribe lo que contaste de al menos un insumo")
        @Size(max = 2000, message = "Son demasiados insumos")
        List<@Valid Linea> lineas) {

    public record Linea(
            @NotNull(message = "Falta el insumo")
            Long insumoId,

            @NotNull(message = "Escribe cuánto contaste")
            @DecimalMin(value = "0", message = "Lo contado no puede ser negativo")
            @Digits(integer = 9, fraction = 3, message = "Lo contado no es válido (máximo 3 decimales)")
            BigDecimal contado) {
    }
}
