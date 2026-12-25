package com.yuzu.backend.compra;

import java.math.BigDecimal;

/**
 * Una compra en la lista. estadoPago: POR_PAGAR, VENCIDA, PAGADA o ANULADA. diasParaVencer: negativo si ya venció, null
 * si no tiene vencimiento. pagadaEn: el día (de Lima) del último pago, solo si ya está pagada.
 */
public record CompraResumenDto(Long id, String fecha, Long proveedorId, String proveedor, String tipoComprobante,
                               String numeroComprobante, String comprobante, String condicion, String venceEn,
                               BigDecimal total, BigDecimal pagado, BigDecimal saldo, String estado, String estadoPago,
                               Long diasParaVencer, int insumos, String pagadaEn) {
}
