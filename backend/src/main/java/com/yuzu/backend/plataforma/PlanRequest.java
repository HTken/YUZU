package com.yuzu.backend.plataforma;

import java.math.BigDecimal;

/** Crear o cambiar un plan. Lo revisa ReglasPlanes (con mensajes en español). */
public record PlanRequest(
        String nombre,
        BigDecimal precioMensual,
        Integer maxUsuarios,
        Integer maxProductos,
        Integer maxMesas,
        Integer maxInsumos,
        /** false = "ya no se vende": no se ofrece a restaurantes nuevos; los que lo usan se quedan con él. */
        Boolean activo) {
}
