package com.yuzu.backend.plataforma;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cómo debió registrarse un pago manual. */
public record CorregirPagoRequest(
        @NotNull(message = "Elige un plan")
        Long planId,

        @NotNull(message = "Indica cuántos meses pagó")
        @Min(value = 1, message = "Renueva al menos 1 mes")
        @Max(value = 12, message = "Puedes renovar hasta 12 meses")
        Integer meses,

        @NotBlank(message = "Elige el método de pago")
        @Pattern(regexp = "EFECTIVO|TRANSFERENCIA|YAPE|PLIN|OTRO", message = "El método de pago no es válido")
        String metodo,

        @Size(max = 100, message = "La referencia no puede pasar de 100 caracteres")
        String referencia,

        @NotNull(message = "Indica cuánto pagó")
        @DecimalMin(value = "0.00", message = "El monto no puede ser negativo")
        @DecimalMax(value = "999999.99", message = "El monto es demasiado grande")
        @Digits(integer = 6, fraction = 2, message = "El monto puede tener hasta 2 decimales")
        BigDecimal monto) {
}
