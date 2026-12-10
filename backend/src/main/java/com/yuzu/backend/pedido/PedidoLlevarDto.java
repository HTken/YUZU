package com.yuzu.backend.pedido;

import java.math.BigDecimal;

/**
 * Un pedido para llevar o delivery en el tablero. estado: ABIERTO (por cobrar) o PAGADO. total: lo que cuesta (con
 * envío y descuentos), o lo cobrado si ya se pagó. Los contadores de platos son como en el mapa de mesas.
 */
public record PedidoLlevarDto(
        Long id,
        String tipo,
        String etiqueta,
        String estado,
        String mozo,
        String abiertoEn,
        EntregaDto entrega,
        String cliente,
        BigDecimal total,
        int productos,
        int pendientes,
        int enCocina,
        int listos) {
}
