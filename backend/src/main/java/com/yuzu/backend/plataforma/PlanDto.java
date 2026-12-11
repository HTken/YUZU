package com.yuzu.backend.plataforma;

import java.math.BigDecimal;

import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.plan.Plan;

/**
 * Un plan, visto desde la consola: sus datos, cuántos restaurantes lo usan, cuántos pagan solo con cobro automático y
 * cuántos de esos cobros siguen con un precio que ya no es el del plan (hay que cancelarlos: ver PlanesService).
 */
public record PlanDto(
        Long id,
        String codigo,
        String nombre,
        BigDecimal precioMensual,
        int maxUsuarios,
        int maxProductos,
        int maxMesas,
        int maxInsumos,
        boolean activo,
        int restaurantes,
        int cobrosAutomaticos,
        int cobrosPorCancelar,
        String actualizadoEn,
        String actualizadoPor) {

    public static PlanDto desde(Plan p, int restaurantes, int cobrosAutomaticos, int cobrosPorCancelar) {
        return new PlanDto(p.getId(), p.getCodigo(), p.getNombre(), p.getPrecioMensual(), p.getMaxUsuarios(),
                p.getMaxProductos(), p.getMaxMesas(), p.getMaxInsumos(), p.isActivo(), restaurantes, cobrosAutomaticos,
                cobrosPorCancelar, p.getActualizadoEn() == null ? null : Tiempo.iso(p.getActualizadoEn()),
                p.getActualizadoPor());
    }
}
