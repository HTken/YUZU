package com.yuzu.backend.pedido;

import jakarta.validation.constraints.NotNull;

/** La mesa a la que se mueve la cuenta, o la que se junta con ella. */
public record MesaDestinoRequest(
        @NotNull(message = "Elige una mesa")
        Long mesaId) {
}
