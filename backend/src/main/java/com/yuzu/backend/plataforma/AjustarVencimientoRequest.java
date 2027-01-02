package com.yuzu.backend.plataforma;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AjustarVencimientoRequest(
        @NotNull(message = "Elige la nueva fecha de vencimiento")
        LocalDate fecha,

        @NotBlank(message = "Escribe por qué cambias la fecha")
        @Size(max = 200, message = "El motivo no puede pasar de 200 caracteres")
        String motivo) {
}
