package com.yuzu.backend.cliente;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Un ajuste de puntos a mano (solo el administrador): positivo suma, negativo resta. El motivo es obligatorio. */
public record AjustePuntosRequest(
        @NotNull(message = "Escribe cuántos puntos sumar o quitar")
        Integer puntos,

        @Size(max = 300, message = "El motivo es demasiado largo")
        String motivo) {
}
