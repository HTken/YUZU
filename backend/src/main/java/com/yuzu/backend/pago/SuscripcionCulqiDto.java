package com.yuzu.backend.pago;

import java.math.BigDecimal;

/**
 * El estado del cobro automático del plan: si está activo y con qué tarjeta. Si está apagado porque cambió el precio
 * del plan o el restaurante pasó a otro plan, {@code canceladoPor} lo dice (CAMBIO_PRECIO o CAMBIO_PLAN) y
 * {@code montoAnterior} es lo que se cobraba, para pedirle en "Mi plan" que lo active de nuevo.
 */
public record SuscripcionCulqiDto(boolean activa, String marcaTarjeta, String ultimosCuatro, String canceladoPor,
                                  BigDecimal montoAnterior, String canceladoEn) {
}
