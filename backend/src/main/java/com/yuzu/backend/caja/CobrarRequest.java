package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cómo se paga la cuenta. La suma de los pagos tiene que ser igual al total de la cuenta (ya con descuentos).
 * Si la cuenta quedó en 0 (una cortesía), no hace falta ningún pago. Puede haber varios pagos con el mismo método
 * (por ejemplo, la cuenta dividida en partes iguales entre varias personas).
 *
 * La propina es opcional y va aparte de los pagos: no suma en el total de la cuenta. Si hay propina, metodoPropina
 * dice con qué se pagó (EFECTIVO, YAPE, PLIN o TARJETA).
 */
public record CobrarRequest(
        @NotNull(message = "Indica cómo se paga la cuenta")
        @Size(max = 20, message = "Son demasiados pagos para una sola cuenta")
        @Valid
        List<PagoRequest> pagos,

        @DecimalMin(value = "0.00", message = "La propina no puede ser negativa")
        @Digits(integer = 8, fraction = 2, message = "La propina puede tener hasta 2 decimales")
        BigDecimal propina,

        @Size(max = 20, message = "El método de pago de la propina no es válido")
        String metodoPropina) {
}
