package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo mínimo de cada cuenta abierta, para pintar el mapa de mesas.
 * enCocina = platos que cocina todavía prepara; listos = platos listos para que el mozo los sirva.
 * mesasUnidas = las otras mesas que ocupa esta cuenta (también se ven ocupadas en el mapa).
 * precuentaEn = cuándo se entregó la precuenta ("Por cobrar"), o null. conComanda = ya se envió algo (si no, todavía
 * se está tomando el pedido).
 */
public record PedidoResumenDto(
        Long id,
        Long mesaId,
        String mozo,
        String abiertoEn,
        BigDecimal total,
        int productos,
        int pendientes,
        int enCocina,
        int listos,
        List<Long> mesasUnidas,
        String precuentaEn,
        boolean conComanda) {
}
