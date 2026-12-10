package com.yuzu.backend.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ReglasDescuentoTest {

    private static final BigDecimal BASE = new BigDecimal("50.00");

    private static ResponseStatusException falla(String tipo, String valor, BigDecimal base) {
        return assertThrows(ResponseStatusException.class,
                () -> ReglasDescuento.validar(tipo, valor == null ? null : new BigDecimal(valor), null, base));
    }

    @Test
    void aceptaPorcentajeYNormalizaElTipo() {
        ReglasDescuento.Descuento d = ReglasDescuento.validar(" porcentaje ", new BigDecimal("10"), "  Cliente   frecuente ",
                BASE);
        assertThat(d.tipo()).isEqualTo(CalculosPedido.PORCENTAJE);
        assertThat(d.valor()).isEqualByComparingTo("10");
        assertThat(d.motivo()).isEqualTo("Cliente frecuente");
    }

    @Test
    void elMotivoEsOpcional() {
        ReglasDescuento.Descuento d = ReglasDescuento.validar("MONTO", new BigDecimal("5"), "   ", BASE);
        assertThat(d.motivo()).isNull();
    }

    @Test
    void rechazaUnTipoDesconocido() {
        assertThat(falla("REGALO", "10", BASE).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(falla(null, "10", BASE).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rechazaValorCeroONegativoONulo() {
        falla("MONTO", "0", BASE);
        falla("MONTO", "-3", BASE);
        falla("MONTO", null, BASE);
    }

    @Test
    void rechazaMasDeDosDecimales() {
        assertThat(falla("MONTO", "1.005", BASE).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void elPorcentajeNoPasaDeCien() {
        falla("PORCENTAJE", "100.01", BASE);
        ReglasDescuento.validar("PORCENTAJE", new BigDecimal("100"), null, BASE);
    }

    @Test
    void elMontoNoPasaDelImporte() {
        ResponseStatusException ex = falla("MONTO", "50.01", BASE);
        assertThat(ex.getReason()).contains("50.01").contains("50.00");
        ReglasDescuento.validar("MONTO", new BigDecimal("50"), null, BASE);
    }

    @Test
    void sinNadaQueDescontarResponde409() {
        assertThat(falla("PORCENTAJE", "10", BigDecimal.ZERO).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void rechazaMotivoMuyLargo() {
        String largo = "a".repeat(ReglasDescuento.MOTIVO_MAXIMO + 1);
        assertThrows(ResponseStatusException.class,
                () -> ReglasDescuento.validar("MONTO", new BigDecimal("1"), largo, BASE));
    }
}
