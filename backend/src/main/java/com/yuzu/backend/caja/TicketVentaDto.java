package com.yuzu.backend.caja;

import com.yuzu.backend.comprobante.ComprobanteDto;
import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.impresion.Formato;
import com.yuzu.backend.negocio.NegocioDto;

/**
 * Todo lo que lleva el ticket de una venta cobrada, listo para imprimir.
 *
 * subtotal = la suma de los importes de las líneas (sin descuentos); descuentos = todo lo descontado (platos +
 * cuenta + canje de puntos); total = lo cobrado. La propina va aparte del total, con su método (null si no hubo).
 * cliente: el nombre del cliente frecuente (o null), con los puntos que ganó y canjeó, y lo que descontaron esos
 * puntos (ya incluido en descuentos). tipo: MESA, PARA_LLEVAR o DELIVERY (en mesa va la etiqueta: "Delivery N.° 12");
 * costoEnvio va dentro del total; contacto, teléfono, dirección y referencia son los de entrega (null en mesa).
 */
public record TicketVentaDto(
        NegocioDto negocio,
        Integer ticket,
        String mesa,
        String mozo,
        String cobradoPor,
        String cobradoEn,
        List<LineaTicketDto> lineas,
        BigDecimal subtotal,
        BigDecimal descuentos,
        BigDecimal total,
        List<PagoDto> pagos,
        BigDecimal propina,
        String propinaMetodo,
        String cliente,
        int puntosGanados,
        int puntosCanjeados,
        BigDecimal descuentoPuntos,
        String tipo,
        BigDecimal costoEnvio,
        String contacto,
        String telefono,
        String direccion,
        String referencia,
        Formato formato,
        String logo,
        /** El salón de la mesa (null si no tiene) y el DNI del cliente frecuente (null si no hay). */
        String salon,
        String clienteDni,
        /** La boleta, factura o nota de crédito (null = nota de venta) y si la venta se anuló. */
        ComprobanteDto comprobante,
        boolean anulado,
        /** El celular del cliente frecuente (para enviarle el documento por WhatsApp), o null. */
        String clienteCelular) {

    /** El mismo documento, mostrado como la nota de crédito que lo anula. */
    public TicketVentaDto conNota(ComprobanteDto nota) {
        return new TicketVentaDto(negocio, ticket, mesa, mozo, cobradoPor, cobradoEn, lineas, subtotal, descuentos,
                total, pagos, propina, propinaMetodo, cliente, puntosGanados, puntosCanjeados, descuentoPuntos, tipo,
                costoEnvio, contacto, telefono, direccion, referencia, formato, logo, salon, clienteDni, nota, false,
                clienteCelular);
    }
}
