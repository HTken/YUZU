package com.yuzu.backend.comprobante;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasComprobanteTest {

    private static final BigDecimal CIEN = new BigDecimal("100.00");

    @Test
    void sinNadaEsNotaDeVenta() {
        assertThat(ReglasComprobante.validar(null, CIEN)).isNull();
        assertThat(ReglasComprobante.validar(datos(null, null, null), CIEN)).isNull();
        assertThat(ReglasComprobante.validar(datos("NOTA_VENTA", "abc", null), CIEN)).isNull();
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("RECIBO", null, null), CIEN))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void laBoletaPideElDniDesdeMasDe700() {
        assertThat(ReglasComprobante.validar(datos("boleta", "  ", null), CIEN).documento()).isNull();
        assertThat(ReglasComprobante.validar(datos("BOLETA", null, null), new BigDecimal("700.00"))).isNotNull();
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("BOLETA", null, null), new BigDecimal("700.01")))
                .hasMessageContaining("S/ 700");
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("BOLETA", "45821904", " "), new BigDecimal("800")))
                .hasMessageContaining("nombre");
        assertThat(ReglasComprobante.validar(datos("BOLETA", "45821904", "Lucía"), new BigDecimal("800")).nombre())
                .isEqualTo("Lucía");
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("BOLETA", "123", null), CIEN))
                .hasMessageContaining("8 números");
    }

    @Test
    void laFacturaPideUnRucQueCuadreYLaRazonSocial() {
        assertThat(ReglasComprobante.validar(datos("FACTURA", "20608133161", "Brain Tech S.A.C."), CIEN).tipo())
                .isEqualTo("FACTURA");
        assertThat(ReglasComprobante.esRuc("10466234970")).isTrue();
        // Un número mal escrito, un inicio que no existe, letras y de menos.
        for (String malo : new String[] { "20608133162", "30608133161", "2060813316A", "2060813316" }) {
            assertThat(ReglasComprobante.esRuc(malo)).as(malo).isFalse();
        }
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("FACTURA", "20608133161", null), CIEN))
                .hasMessageContaining("razón social");
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("FACTURA", null, "X"), CIEN))
                .hasMessageContaining("RUC");
    }

    @Test
    void unaCortesiaNoLlevaBoleta() {
        assertThatThrownBy(() -> ReglasComprobante.validar(datos("BOLETA", null, null), BigDecimal.ZERO))
                .hasMessageContaining("Nota de venta");
    }

    @Test
    void cadaTipoTieneSuSerie() {
        assertThat(ReglasComprobante.numero(ReglasComprobante.serie("BOLETA"), 12)).isEqualTo("B001-00000012");
        assertThat(ReglasComprobante.serie("FACTURA")).isEqualTo("F001");
        assertThat(ReglasComprobante.serieNota("BOLETA")).isEqualTo("BC01");
        assertThat(ReglasComprobante.serieNota("FACTURA")).isEqualTo("FC01");
    }

    private static ComprobanteRequest datos(String tipo, String documento, String nombre) {
        return new ComprobanteRequest(tipo, documento, nombre, null);
    }
}
