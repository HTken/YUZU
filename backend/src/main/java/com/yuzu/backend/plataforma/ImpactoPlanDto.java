package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.util.List;

/**
 * Qué pasaría al guardar los cambios de un plan, para avisar antes: si cambia el precio, a qué restaurantes se les
 * cancela el cobro automático, cuáles ya tienen más de lo que permiten los límites nuevos y si deja de venderse.
 */
public record ImpactoPlanDto(
        int restaurantes,
        boolean cambiaPrecio,
        BigDecimal precioAnterior,
        BigDecimal precioNuevo,
        List<String> cobrosACancelar,
        List<ExcesoDto> excesos,
        boolean dejaDeVenderse) {

    /** Un restaurante que ya pasa uno o más límites nuevos: "15 mesas activas (el límite nuevo es 10)". */
    public record ExcesoDto(Long restauranteId, String restaurante, List<String> detalles) {
    }
}
