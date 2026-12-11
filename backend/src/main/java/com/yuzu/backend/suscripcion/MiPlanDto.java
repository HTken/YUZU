package com.yuzu.backend.suscripcion;

import java.math.BigDecimal;

/** Resumen del plan del restaurante que inició sesión. */
public record MiPlanDto(
        String plan,
        BigDecimal precioMensual,
        int maxUsuarios,
        int usuariosActivos,
        int maxProductos,
        int productosActivos,
        int maxMesas,
        int mesasActivas,
        int maxInsumos,
        int insumosActivos,
        String venceEn,
        int diasRestantes,
        String estado,
        /**
         * Si su cobro automático se desactivó porque cambió el precio del plan (CAMBIO_PRECIO) o pasó a otro plan
         * (CAMBIO_PLAN) y todavía no lo activó de nuevo. Si no, viene vacío.
         */
        String cobroAutomaticoCanceladoPor) {
}
