package com.yuzu.backend.opciones;

import java.math.BigDecimal;

/**
 * Una opción elegida en un plato pedido, copiada como estaba al pedir (si la carta cambia, la cuenta no). id: la opción
 * de la carta, para poder volver a marcarla al cambiarla.
 */
public record OpcionElegida(Long id, String grupo, String nombre, BigDecimal precio) {
}
