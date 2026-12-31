package com.yuzu.backend.inventario;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

/** "¿Cómo lo compras?": cuánto trae la presentación (en la unidad del insumo) y cuánto cuesta. */
public record CostoInsumoRequest(
        @Size(max = 40, message = "La presentación no puede pasar de 40 caracteres")
        String presentacion,

        /** cantidad y total: las dos cosas o ninguna. */
        @DecimalMin(value = "0", inclusive = false, message = "Lo que trae debe ser mayor a 0")
        @Digits(integer = 9, fraction = 3, message = "Lo que trae no es válido (máximo 3 decimales)")
        BigDecimal cantidad,

        @DecimalMin(value = "0", inclusive = false, message = "Lo que te costó debe ser mayor a 0")
        @Digits(integer = 8, fraction = 2, message = "Lo que te costó puede tener hasta 2 decimales")
        BigDecimal total,

        @DecimalMin(value = "0", message = "La merma no puede ser negativa")
        @DecimalMax(value = "90", message = "La merma no puede pasar de 90 %")
        @Digits(integer = 2, fraction = 2, message = "La merma puede tener hasta 2 decimales")
        BigDecimal mermaPct,

        Long proveedorId) {
}
