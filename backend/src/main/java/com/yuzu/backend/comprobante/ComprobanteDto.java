package com.yuzu.backend.comprobante;

/** El comprobante de una venta, para mostrarlo e imprimirlo. */
public record ComprobanteDto(
        String tipo,
        /** "B001-00000012". */
        String numero,
        String documento,
        String nombre,
        String direccion,
        /** En una nota de crédito: la boleta o factura que anula, y por qué. */
        String anula,
        String motivo) {

    static ComprobanteDto de(Comprobante c, String anula, String motivo) {
        return new ComprobanteDto(c.getTipo(), ReglasComprobante.numero(c.getSerie(), c.getNumero()),
                c.getClienteDocumento(), c.getClienteNombre(), c.getClienteDireccion(), anula, motivo);
    }
}
