package com.yuzu.backend.pedido;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Un descuento a un plato o a toda la cuenta. tipo: PORCENTAJE (valor 10 = 10 %) o MONTO (valor en soles).
 * El motivo es opcional.
 */
public record DescuentoRequest(
        @NotBlank(message = "Elige si el descuento es en porcentaje o en soles")
        String tipo,

        @NotNull(message = "Escribe el descuento")
        @DecimalMin(value = "0.01", message = "Escribe un descuento mayor a 0")
        @Digits(integer = 8, fraction = 2, message = "El descuento puede tener hasta 2 decimales")
        BigDecimal valor,

        @Size(max = 120, message = "El motivo del descuento no puede pasar de 120 caracteres")
        String motivo) {
}
