package com.yuzu.backend.comprobante;

import jakarta.validation.constraints.Size;

/** Qué comprobante quiere el cliente al pagar. Sin nada (o NOTA_VENTA) sale el ticket de siempre. */
public record ComprobanteRequest(
        @Size(max = 12, message = "El tipo de comprobante no es válido")
        String tipo,

        @Size(max = 20, message = "El documento no es válido")
        String documento,

        @Size(max = 150, message = "El nombre no puede pasar de 150 caracteres")
        String nombre,

        @Size(max = 200, message = "La dirección no puede pasar de 200 caracteres")
        String direccion) {
}
