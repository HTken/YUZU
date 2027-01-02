package com.yuzu.backend.caja;

import com.yuzu.backend.comprobante.ComprobanteDto;
import java.math.BigDecimal;

/**
 * Constancia del cobro, para mostrar el número de ticket. La propina va aparte del total. Si la venta tiene cliente
 * frecuente: su nombre, los puntos que ganó y canjeó, y su saldo de puntos después del cobro (si no, cliente y
 * saldoPuntos son null).
 */
public record CobroDto(Long pedidoId, int ticket, BigDecimal total, BigDecimal propina, String cobradoEn,
                       String cliente, int puntosGanados, int puntosCanjeados, Integer saldoPuntos,
                       ComprobanteDto comprobante) {
}
