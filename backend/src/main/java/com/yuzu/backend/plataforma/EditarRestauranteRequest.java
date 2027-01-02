package com.yuzu.backend.plataforma;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Los datos que se escribieron al crearlo y se pueden corregir (el subdominio no: rompería sus enlaces y sus QR). */
public record EditarRestauranteRequest(
        @NotBlank(message = "El nombre del restaurante es obligatorio")
        @Size(max = 150, message = "El nombre no puede pasar de 150 caracteres")
        String nombre,

        @Size(max = 20, message = "El RUC tiene 11 números")
        String ruc,

        @Size(max = 25, message = "El WhatsApp es demasiado largo")
        String whatsapp) {
}
