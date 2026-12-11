package com.yuzu.backend.compra;

import java.math.BigDecimal;

/** Un pago (o abono) de una compra. deCaja: si salió en efectivo de la caja abierta. */
public record PagoProveedorRequest(BigDecimal monto, String metodo, Boolean deCaja, String nota) {
}
