package com.yuzu.backend.pedido;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ActualizarItemRequest(
        @NotNull(message = "La cantidad es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser de al menos 1")
        @Max(value = 99, message = "La cantidad no puede pasar de 99")
        Integer cantidad,

        @Size(max = 150, message = "La nota no puede pasar de 150 caracteres")
        String nota,

        /** Si no viene, se conservan las opciones que tenía. */
        @Size(max = 100, message = "Son demasiadas opciones")
        List<Long> opciones) {
}
