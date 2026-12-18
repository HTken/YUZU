package com.yuzu.backend.plataforma;

import jakarta.validation.constraints.NotBlank;

/** Mi cuenta > Cambiar contraseña. La nueva se escribe dos veces en la pantalla; aquí llega una sola. */
public record CambiarClaveRequest(
        @NotBlank(message = "Escribe tu contraseña actual") String claveActual,
        @NotBlank(message = "Escribe la contraseña nueva") String claveNueva) {
}
