package com.yuzu.backend.pedido;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pasar un pedido para llevar o delivery a otra etapa. repartidor: solo para mandarlo "en camino". */
public record EtapaRequest(
        @NotBlank(message = "Indica la etapa")
        String etapa,

        @Size(max = 200, message = "El nombre del repartidor es demasiado largo")
        String repartidor) {
}
