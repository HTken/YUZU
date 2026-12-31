package com.yuzu.backend.cocina;

import java.util.List;

/** Un plato por preparar dentro de un ticket de cocina. */
public record ItemCocinaDto(
        Long id,
        String nombre,
        int cantidad,
        String nota,
        /** Los toppings y opciones elegidos, solo los nombres. */
        List<String> opciones) {
}
