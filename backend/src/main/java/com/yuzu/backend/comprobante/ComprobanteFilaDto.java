package com.yuzu.backend.comprobante;

import java.math.BigDecimal;

/** Una fila de la pantalla "Boletas y facturas". */
public record ComprobanteFilaDto(
        /** La venta de la que sale. */
        Long pedidoId,
        /** Solo en las notas de crédito: su propio id. */
        Long notaId,
        /** NOTA_VENTA, BOLETA, FACTURA o NOTA_CREDITO. */
        String tipo,
        /** "B001-00000012"; en la nota de venta, el número de ticket ("000123"). */
        String numero,
        /** Fecha en hora UTC (2026-11-18T07:05:12Z). */
        String fecha,
        String documento,
        String nombre,
        BigDecimal total,
        boolean anulado,
        /** En una nota de crédito: el número de lo que anula. */
        String anula) {
}
