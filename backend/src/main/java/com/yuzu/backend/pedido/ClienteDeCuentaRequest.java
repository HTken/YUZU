package com.yuzu.backend.pedido;

import jakarta.validation.constraints.NotNull;

/** El cliente frecuente que se pone en la cuenta. */
public record ClienteDeCuentaRequest(
        @NotNull(message = "Elige un cliente")
        Long clienteId) {
}
