package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Una venta cobrada a un cliente (fecha en hora UTC). */
public record VisitaClienteFila(Long pedidoId, Integer ticket, LocalDateTime fecha, String mesa, BigDecimal total,
                                int puntosGanados, int puntosCanjeados, String tipo, Integer numeroOrden,
                                Long restauranteId) {
}
