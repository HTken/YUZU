package com.yuzu.backend.reserva;

/** CANCELADA, NO_LLEGO o PENDIENTE (volver a dejarla pendiente). "Llegó" tiene su propio pedido. */
public record EstadoReservaRequest(String estado) {
}
