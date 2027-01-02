package com.yuzu.backend.caja;

import com.yuzu.backend.comprobante.ComprobanteRequest;
import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cobrar por separado una parte de la cuenta: qué platos (y cuántas unidades de cada uno) paga esta persona, cómo los
 * paga y su propina (opcional). Los pagos suman exactamente lo que cuesta la parte.
 */
public record CobrarParteRequest(
        @NotEmpty(message = "Elige al menos un plato para cobrar por separado")
        @Size(max = 100, message = "Son demasiados platos")
        @Valid
        List<Plato> items,

        @NotNull(message = "Indica cómo se paga")
        @Size(max = 20, message = "Son demasiados pagos para una sola cuenta")
        @Valid
        List<PagoRequest> pagos,

        @DecimalMin(value = "0.00", message = "La propina no puede ser negativa")
        @Digits(integer = 8, fraction = 2, message = "La propina puede tener hasta 2 decimales")
        BigDecimal propina,

        @Size(max = 20, message = "El método de pago de la propina no es válido")
        String metodoPropina,

        /**
         * El cliente frecuente de esta venta (gana sus puntos y puede canjear). Si no se manda: al cobrar toda la
         * cuenta, el de la cuenta; al cobrar por separado, ninguno.
         */
        Long clienteId,

        /** Puntos del cliente que se canjean como descuento. Opcional. */
        @Min(value = 0, message = "Los puntos a canjear no pueden ser negativos")
        Integer puntosCanjear,

        /** Boleta o factura. Sin nada sale la nota de venta (el ticket de siempre). */
        @Valid
        ComprobanteRequest comprobante) {

    /** Un plato de la cuenta y cuántas de sus unidades se cobran. */
    public record Plato(
            @NotNull(message = "Elige un plato")
            Long itemId,

            @NotNull(message = "Indica cuántas unidades se cobran")
            @Min(value = 1, message = "Cobra al menos 1 unidad")
            @Max(value = 99, message = "Son demasiadas unidades")
            Integer cantidad) {
    }
}
