package com.yuzu.backend.cocina;

import java.util.List;

/** Un plato que cocina ya marcó como listo y que todavía no se sirvió. */
public record ListoCocinaDto(
        Long id,
        Long pedidoId,
        String mesa,
        String nombre,
        int cantidad,
        String nota,
        String listoEn,
        long areaId,
        /** Los toppings y opciones elegidos, solo los nombres. */
        List<String> opciones) {
}
