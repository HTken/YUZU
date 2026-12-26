package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;

/** Lo que lleva una precuenta. vez: 1 la primera; desde 2 sale marcada como copia. descuentos: de platos y cuenta. */
public record PrecuentaContenido(
        String etiqueta,
        String salon,
        String mozo,
        String cliente,
        String hora,
        int vez,
        List<LineaPrecuenta> items,
        BigDecimal subtotal,
        BigDecimal descuentos,
        BigDecimal envio,
        BigDecimal total,
        /** MESA, PARA_LLEVAR o DELIVERY. contacto, teléfono, dirección y referencia son los de entrega. */
        String tipo,
        String clienteDni,
        String contacto,
        String telefono,
        String direccion,
        String referencia) {
}
