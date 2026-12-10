package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Visitas, gasto total y última visita (hora UTC) de un cliente. */
public record EstadisticaClienteFila(Long clienteId, Long visitas, BigDecimal gastado, LocalDateTime ultimaVisita) {
}
