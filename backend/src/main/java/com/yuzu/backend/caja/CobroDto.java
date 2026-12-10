package com.yuzu.backend.caja;

import java.math.BigDecimal;

/** Constancia del cobro, para mostrar el número de ticket. La propina va aparte del total. */
public record CobroDto(Long pedidoId, int ticket, BigDecimal total, BigDecimal propina, String cobradoEn) {
}
