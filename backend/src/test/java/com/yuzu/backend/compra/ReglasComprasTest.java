package com.yuzu.backend.compra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.compra.ReglasCompras.Linea;

class ReglasComprasTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 11);

    private static String error(HttpStatus estado, Executable accion) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, accion);
        assertEquals(estado, e.getStatusCode());
        return e.getReason();
    }

    private static BigDecimal s(String valor) {
        return new BigDecimal(valor);
    }

    // ---------------------------------------------------------------- proveedor

    @Test
    void limpiaLosDatosDelProveedor() {
        ReglasCompras.DatosProveedor d = ReglasCompras.proveedor("  Distribuidora   Norte ", "20100070970",
                " Juan ", "987 654 321", "ventas@norte.pe", null, 15, "");
        assertEquals("Distribuidora Norte", d.nombre());
        assertEquals("20100070970", d.ruc());
        assertEquals("Juan", d.contacto());
        assertEquals("987 654 321", d.telefono());
        assertEquals(15, d.diasCredito());
        assertNull(d.notas());
    }

    @Test
    void noAceptaDatosMalosDelProveedor() {
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.proveedor("A", null, null, null, null, null, null,
                null)).contains("nombre del proveedor"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.proveedor("Norte", "20100070971", null, null,
                null, null, null, null)).contains("RUC no es válido"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.proveedor("Norte", null, null, null, "norte",
                null, null, null)).contains("correo"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.proveedor("Norte", null, null, "abc", null, null,
                null, null)).contains("teléfono"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.proveedor("Norte", null, null, null, null, null,
                400, null)).contains("de 0 a 365"));
    }

    // ------------------------------------------------------------------- compra

    @Test
    void elComprobanteLlevaNumeroSalvoSinComprobante() {
        ReglasCompras.Comprobante f = ReglasCompras.comprobante("factura", " f001-123 ");
        assertEquals("FACTURA", f.tipo());
        assertEquals("F001-123", f.numero());
        assertNull(ReglasCompras.comprobante("NINGUNO", "lo que sea").numero());
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.comprobante("BOLETA", " "))
                .contains("número de la boleta"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.comprobante("RECIBO", "1"))
                .contains("factura, boleta, guía"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.comprobante("FACTURA", "F001#1"))
                .contains("letras, números y guiones"));
        assertEquals("Factura F001-123", ReglasCompras.textoComprobante("FACTURA", "F001-123"));
        assertEquals("Sin comprobante", ReglasCompras.textoComprobante("NINGUNO", null));
    }

    @Test
    void laFechaNoPuedeSerFuturaNiDeHaceMasDeUnAnio() {
        assertEquals(HOY, ReglasCompras.fecha(HOY, HOY));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.fecha(HOY.plusDays(1), HOY)).contains("futura"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.fecha(HOY.minusDays(400), HOY))
                .contains("más de un año"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.fecha(null, HOY)).contains("día de la compra"));
    }

    @Test
    void contadoSinVencimientoYCreditoConVencimiento() {
        assertNull(ReglasCompras.vencimiento("CONTADO", HOY.plusDays(30), HOY));
        assertEquals(HOY.plusDays(15), ReglasCompras.vencimiento("CREDITO", HOY.plusDays(15), HOY));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.vencimiento("CREDITO", null, HOY))
                .contains("hasta cuándo"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.vencimiento("CREDITO", HOY.minusDays(1), HOY))
                .contains("antes del día de la compra"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.condicion("FIADO")).contains("contado o a crédito"));
    }

    @Test
    void lasLineasDeLaCompra() {
        List<Linea> limpias = ReglasCompras.lineas(List.of(new Linea(1L, s("2.5"), s("37.456")),
                new Linea(2L, s("12"), s("0"))));
        assertEquals(s("37.46"), limpias.get(0).costoTotal());
        assertEquals(s("37.46"), ReglasCompras.total(limpias));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(List.of())).contains("al menos un insumo"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(List.of(new Linea(1L, s("1"), s("5")),
                new Linea(1L, s("2"), s("9"))))).contains("dos veces"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(List.of(new Linea(1L, s("0"), s("5")))))
                .contains("mayor a 0"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(List.of(new Linea(1L, s("1"), s("-1")))))
                .contains("mayor a S/ 0.00"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(List.of(new Linea(1L, s("1"), s("0")))))
                .contains("total de la compra"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.lineas(Arrays.asList(new Linea(null, s("1"),
                s("1")))))
                .contains("Elige el insumo"));
        assertEquals(s("15.0000"), ReglasCompras.costoUnitario(s("37.50"), s("2.5")));
        assertEquals(s("3.3333"), ReglasCompras.costoUnitario(s("10.00"), s("3")));
    }

    // -------------------------------------------------------------------- pagos

    @Test
    void unPagoNoPuedePasarDeLoQueFalta() {
        assertEquals(s("40.00"), ReglasCompras.pago(s("40"), "EFECTIVO", true, s("100.00")));
        assertEquals(s("100.00"), ReglasCompras.pago(s("100"), "YAPE", false, s("100.00")));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.pago(s("100.01"), "YAPE", false, s("100.00")))
                .contains("más de lo que falta pagar de esta compra (S/ 100.00)"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.pago(s("0"), "YAPE", false, s("100.00")))
                .contains("mayor a S/ 0.00"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasCompras.pago(s("5"), "YAPE", false, s("0.00")))
                .contains("ya está pagada"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.pago(s("5"), "YAPE", true, s("10.00")))
                .contains("Solo un pago en efectivo puede salir de la caja"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.metodo("CHEQUE")).contains("efectivo, transferencia"));
    }

    @Test
    void elEstadoDelPago() {
        assertEquals("PAGADA", ReglasCompras.estadoPago("REGISTRADA", s("100"), s("100"), null, HOY));
        assertEquals("POR_PAGAR", ReglasCompras.estadoPago("REGISTRADA", s("100"), s("40"), HOY, HOY));
        assertEquals("VENCIDA", ReglasCompras.estadoPago("REGISTRADA", s("100"), s("40"), HOY.minusDays(1), HOY));
        assertEquals("POR_PAGAR", ReglasCompras.estadoPago("REGISTRADA", s("100"), s("0"), null, HOY));
        assertEquals("ANULADA", ReglasCompras.estadoPago("ANULADA", s("100"), s("0"), HOY.minusDays(9), HOY));
        assertEquals(3L, ReglasCompras.diasParaVencer(HOY.plusDays(3), HOY));
        assertEquals(-2L, ReglasCompras.diasParaVencer(HOY.minusDays(2), HOY));
        assertNull(ReglasCompras.diasParaVencer(null, HOY));
    }

    @Test
    void loQueQuedaEscritoEnLaCaja() {
        assertEquals("Pago a Distribuidora Norte (Factura F001-123)",
                ReglasCompras.conceptoCaja("Pago a", "Distribuidora Norte", "Factura F001-123"));
        String largo = ReglasCompras.conceptoCaja("Pago a", "X".repeat(150), "Factura F001-123");
        assertEquals(120, largo.length());
        assertTrue(largo.endsWith("…"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.motivo("ok")).contains("por qué se anula"));
    }

    @Test
    void descuentoEIgv() {
        ReglasCompras.Totales incluido = ReglasCompras.totales(s("118"), s("0"), "INCLUIDO");
        assertEquals(s("118.00"), incluido.total());
        assertEquals(s("18.00"), incluido.igv());

        ReglasCompras.Totales sumado = ReglasCompras.totales(s("110"), s("10"), "SUMADO");
        assertEquals(s("18.00"), sumado.igv());
        assertEquals(s("118.00"), sumado.total());

        ReglasCompras.Totales exonerado = ReglasCompras.totales(s("50"), null, "EXONERADO");
        assertEquals(s("50.00"), exonerado.total());
        assertEquals(s("0.00"), exonerado.igv());

        assertNull(ReglasCompras.igvModo(" "));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.igvModo("OTRO")).contains("IGV"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasCompras.totales(s("50"), s("50"), null))
                .contains("descuento"));
    }

    @Test
    void elTotalSeReparteSinPerderCentimos() {
        List<BigDecimal> costos = ReglasCompras.repartir(List.of(s("10"), s("10"), s("10")), s("10.00"));
        assertEquals(s("10.00"), costos.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(List.of(s("3.33"), s("3.34"), s("3.33")), costos);
    }

    @Test
    void laNotaDeVentaEsUnComprobante() {
        assertEquals("Nota de venta 001-5",
                ReglasCompras.textoComprobante(ReglasCompras.comprobante("nota_venta", "001-5").tipo(), "001-5"));
    }
}
