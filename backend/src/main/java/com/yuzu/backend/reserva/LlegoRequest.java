package com.yuzu.backend.reserva;

import java.util.List;

/** En qué mesas se sienta (la primera es la principal). Vacío = las de la reserva. */
public record LlegoRequest(List<Long> mesaIds) {
}
