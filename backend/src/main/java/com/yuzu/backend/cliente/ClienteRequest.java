package com.yuzu.backend.cliente;

import java.time.LocalDate;

import jakarta.validation.constraints.Size;

/** Los datos de un cliente al registrarlo o editarlo. El servidor los revisa y limpia (ver ReglasCliente). */
public record ClienteRequest(
        @Size(max = 20, message = "El DNI debe tener 8 números")
        String dni,

        @Size(max = 200, message = "El nombre es demasiado largo")
        String nombre,

        @Size(max = 20, message = "El celular debe tener 9 números y empezar con 9")
        String celular,

        @Size(max = 200, message = "El correo es demasiado largo")
        String correo,

        /** Fecha en formato 1990-05-21. Opcional. */
        LocalDate cumpleanos,

        @Size(max = 400, message = "Las notas son demasiado largas")
        String notas) {
}
