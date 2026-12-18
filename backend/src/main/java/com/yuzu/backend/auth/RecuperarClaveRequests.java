package com.yuzu.backend.auth;

import jakarta.validation.constraints.NotBlank;

/** Lo que manda la pantalla "Olvidé mi contraseña" (sin sesión). El restaurante sale de la dirección (subdominio). */
public final class RecuperarClaveRequests {

    private RecuperarClaveRequests() {
    }

    public record Pedir(
            @NotBlank(message = "Falta el restaurante") String subdominio,
            @NotBlank(message = "Escribe tu usuario") String usuario) {
    }

    public record Cambiar(
            @NotBlank(message = "Falta el restaurante") String subdominio,
            @NotBlank(message = "Escribe tu usuario") String usuario,
            @NotBlank(message = "Escribe el código que te llegó al correo") String codigo,
            @NotBlank(message = "Escribe la contraseña nueva") String claveNueva) {
    }

    public record PedirCodigoCorreo(@NotBlank(message = "Escribe tu correo") String correo) {
    }

    public record ConfirmarCorreo(@NotBlank(message = "Escribe el código que te llegó al correo") String codigo) {
    }

    public record Mensaje(String mensaje) {
    }
}
