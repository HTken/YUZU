package com.yuzu.backend.inventario;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** insumoIds: los insumos que van en esta categoría. Si no se envía, no se mueve ninguno. */
public record CategoriaInsumoRequest(
        @NotBlank(message = "Escribe el nombre de la categoría")
        @Size(max = 40, message = "El nombre no puede pasar de 40 caracteres")
        String nombre,

        @Size(max = 2000, message = "Son demasiados insumos")
        List<Long> insumoIds) {
}
