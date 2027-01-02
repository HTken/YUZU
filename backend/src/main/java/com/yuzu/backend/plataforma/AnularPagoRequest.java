package com.yuzu.backend.plataforma;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnularPagoRequest(
        @NotBlank(message = "Escribe por qué se anula")
        @Size(max = 200, message = "El motivo no puede pasar de 200 caracteres")
        String motivo) {
}
