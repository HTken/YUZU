package com.yuzu.backend.envivo;

/**
 * Aviso para el mozo que abrió una cuenta: cocina acaba de dejar listos {@code platos} de sus platos.
 * Se manda solo cuando el cambio ya quedó guardado (ver {@link AvisosEnVivo}).
 *
 * @param mesaId   la mesa de la cuenta, o null si es para llevar o delivery
 * @param etiqueta cómo se llama la cuenta en pantalla: "Mesa 3", "Delivery N.° 4"
 */
public record PlatosListos(Long restauranteId, Long mozoId, Long pedidoId, String tipo, Long mesaId, String etiqueta,
                           int platos) {
}
