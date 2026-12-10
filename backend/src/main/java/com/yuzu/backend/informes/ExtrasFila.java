package com.yuzu.backend.informes;

import java.math.BigDecimal;

/** Lo descontado y las propinas de las cuentas cobradas de un periodo. Sin ventas, la base devuelve null: vale 0. */
public record ExtrasFila(BigDecimal descuentos, BigDecimal propinas) {

    public ExtrasFila {
        descuentos = descuentos == null ? BigDecimal.ZERO : descuentos;
        propinas = propinas == null ? BigDecimal.ZERO : propinas;
    }
}
