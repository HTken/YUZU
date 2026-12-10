package com.yuzu.backend.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CalculosPuntosTest {

    private static final BigDecimal DIEZ = new BigDecimal("10.00");
    private static final BigDecimal DIEZ_CENTIMOS = new BigDecimal("0.10");

    // --------------------------------------------------------------- ganar

    @Test
    void soloCuentanLosTramosCompletos() {
        assertThat(CalculosPuntos.ganados(new BigDecimal("59.90"), DIEZ)).isEqualTo(5);
        assertThat(CalculosPuntos.ganados(new BigDecimal("60.00"), DIEZ)).isEqualTo(6);
        assertThat(CalculosPuntos.ganados(new BigDecimal("9.99"), DIEZ)).isZero();
    }

    @Test
    void sinPagoNoHayPuntos() {
        assertThat(CalculosPuntos.ganados(BigDecimal.ZERO, DIEZ)).isZero();
        assertThat(CalculosPuntos.ganados(null, DIEZ)).isZero();
    }

    @Test
    void unPuntoPorSol() {
        assertThat(CalculosPuntos.ganados(new BigDecimal("84.50"), BigDecimal.ONE)).isEqualTo(84);
    }

    // -------------------------------------------------------------- canjear

    @Test
    void elMontoDelCanjeEsPuntosPorValor() {
        assertThat(CalculosPuntos.montoCanje(230, DIEZ_CENTIMOS)).isEqualByComparingTo("23.00");
        assertThat(CalculosPuntos.montoCanje(0, DIEZ_CENTIMOS)).isEqualByComparingTo("0");
    }

    @Test
    void elMaximoCanjeableNoPasaDelSaldoNiDelTotal() {
        assertThat(CalculosPuntos.maximoCanjeable(230, DIEZ_CENTIMOS, new BigDecimal("50.00"))).isEqualTo(230);
        assertThat(CalculosPuntos.maximoCanjeable(230, DIEZ_CENTIMOS, new BigDecimal("12.35"))).isEqualTo(123);
        assertThat(CalculosPuntos.maximoCanjeable(-5, DIEZ_CENTIMOS, new BigDecimal("50.00"))).isZero();
    }

    @Test
    void sinCanjeNoDescuentaNada() {
        assertThat(CalculosPuntos.canje(null, 100, true, DIEZ_CENTIMOS, DIEZ)).isEqualByComparingTo("0");
        assertThat(CalculosPuntos.canje(0, null, false, DIEZ_CENTIMOS, DIEZ)).isEqualByComparingTo("0");
    }

    @Test
    void unCanjeValidoDevuelveElDescuento() {
        assertThat(CalculosPuntos.canje(100, 230, true, DIEZ_CENTIMOS, new BigDecimal("50.00")))
                .isEqualByComparingTo("10.00");
    }

    @Test
    void noSeCanjeaSinClienteNiConElProgramaApagado() {
        assertThrows(ResponseStatusException.class,
                () -> CalculosPuntos.canje(10, null, true, DIEZ_CENTIMOS, DIEZ));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> CalculosPuntos.canje(10, 100, false, DIEZ_CENTIMOS, DIEZ));
        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void noSeCanjeaMasDeLoQueTiene() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> CalculosPuntos.canje(300, 230, true, DIEZ_CENTIMOS, new BigDecimal("100.00")));
        assertThat(ex.getReason()).contains("230");
    }

    @Test
    void elDescuentoNoPasaDelTotalYDiceElMaximo() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> CalculosPuntos.canje(200, 230, true, DIEZ_CENTIMOS, new BigDecimal("12.35")));
        assertThat(ex.getReason()).contains("20.00").contains("12.35").contains("123");
    }

    @Test
    void noSeCanjeanPuntosNegativos() {
        assertThrows(ResponseStatusException.class,
                () -> CalculosPuntos.canje(-5, 230, true, DIEZ_CENTIMOS, DIEZ));
    }
}
