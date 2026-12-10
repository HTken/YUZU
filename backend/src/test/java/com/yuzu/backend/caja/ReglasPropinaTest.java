package com.yuzu.backend.caja;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasPropinaTest {

    private static final BigDecimal TOPE = new BigDecimal("80.00");

    @Test
    void sinPropinaEsCeroYSinMetodo() {
        assertThat(ReglasPropina.validar(null, null, TOPE)).isEqualTo(ReglasPropina.Propina.NINGUNA);
        assertThat(ReglasPropina.validar(BigDecimal.ZERO, "YAPE", TOPE).metodo()).isNull();
    }

    @Test
    void aceptaPropinaYNormalizaElMetodo() {
        ReglasPropina.Propina p = ReglasPropina.validar(new BigDecimal("8"), " yape ", TOPE);
        assertThat(p.monto()).isEqualByComparingTo("8.00");
        assertThat(p.metodo()).isEqualTo(PagoPedido.YAPE);
        assertThat(p.efectivo()).isEqualByComparingTo("0");
    }

    @Test
    void laPropinaEnEfectivoEntraAlCajon() {
        assertThat(ReglasPropina.validar(new BigDecimal("4.50"), "EFECTIVO", TOPE).efectivo())
                .isEqualByComparingTo("4.50");
    }

    @Test
    void conPropinaElMetodoEsObligatorioYValido() {
        assertThrows(ResponseStatusException.class, () -> ReglasPropina.validar(BigDecimal.ONE, null, TOPE));
        assertThrows(ResponseStatusException.class, () -> ReglasPropina.validar(BigDecimal.ONE, "  ", TOPE));
        assertThrows(ResponseStatusException.class, () -> ReglasPropina.validar(BigDecimal.ONE, "BITCOIN", TOPE));
    }

    @Test
    void rechazaNegativaYMasDeDosDecimales() {
        assertThrows(ResponseStatusException.class, () -> ReglasPropina.validar(new BigDecimal("-1"), "YAPE", TOPE));
        assertThrows(ResponseStatusException.class, () -> ReglasPropina.validar(new BigDecimal("1.005"), "YAPE", TOPE));
    }

    @Test
    void noPasaDelConsumoDeLaMesa() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReglasPropina.validar(new BigDecimal("80.01"), "EFECTIVO", TOPE));
        assertThat(ex.getReason()).contains("80.00");
        ReglasPropina.validar(new BigDecimal("80"), "EFECTIVO", TOPE);
    }

    @Test
    void alAnularSeDevuelveTambienLaPropinaEnEfectivo() {
        PagoPedido efectivo = new PagoPedido();
        efectivo.setMetodo(PagoPedido.EFECTIVO);
        efectivo.setMonto(new BigDecimal("30.00"));
        PagoPedido yape = new PagoPedido();
        yape.setMetodo(PagoPedido.YAPE);
        yape.setMonto(new BigDecimal("20.00"));

        assertThat(ReglasAnulacion.efectivoDeLaVenta(List.of(efectivo, yape), new BigDecimal("5.00"), "EFECTIVO"))
                .isEqualByComparingTo("35.00");
        assertThat(ReglasAnulacion.efectivoDeLaVenta(List.of(efectivo, yape), new BigDecimal("5.00"), "TARJETA"))
                .isEqualByComparingTo("30.00");
    }
}
