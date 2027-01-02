package com.yuzu.backend.pedido;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

/**
 * Crear un pedido para llevar o delivery, o cambiar sus datos de entrega. tipo solo se usa al crear (PARA_LLEVAR o
 * DELIVERY). clienteId: el cliente frecuente, opcional. El servidor revisa y limpia todo (ver ReglasEntrega).
 */
public record EntregaRequest(
        @Size(max = 20, message = "Elige si el pedido es para llevar o delivery")
        String tipo,

        @Size(max = 200, message = "El nombre es demasiado largo")
        String contactoNombre,

        @Size(max = 30, message = "El teléfono es demasiado largo")
        String contactoTelefono,

        @Size(max = 300, message = "La dirección es demasiado larga")
        String direccion,

        @Size(max = 300, message = "La referencia es demasiado larga")
        String referencia,

        @Digits(integer = 8, fraction = 2, message = "El costo de envío puede tener hasta 2 decimales")
        BigDecimal costoEnvio,

        @Digits(integer = 8, fraction = 2, message = "\"Paga con\" puede tener hasta 2 decimales")
        BigDecimal pagaCon,

        @Size(max = 300, message = "La nota es demasiado larga")
        String nota,

        Long clienteId,

        /** Enlace de Google o Apple Maps, o coordenadas, de un delivery. Opcional. */
        @Size(max = 1000, message = "El enlace del mapa es demasiado largo")
        String ubicacion) {
}
