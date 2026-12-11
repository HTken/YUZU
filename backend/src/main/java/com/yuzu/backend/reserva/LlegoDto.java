package com.yuzu.backend.reserva;

/** El cliente llegó: la reserva actualizada y la mesa principal donde se abrió su cuenta. */
public record LlegoDto(ReservaDto reserva, Long mesaId, Long pedidoId) {
}
