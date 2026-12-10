package com.yuzu.backend.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ReglasMesasTest {

    private static final Long CUENTA = 10L;
    private static final Long MESA_ACTUAL = 1L;

    private static ReglasMesas.Destino libre(Long id) {
        return new ReglasMesas.Destino(id, "Mesa " + id, true, null, null);
    }

    private static ResponseStatusException falla(org.junit.jupiter.api.function.Executable accion) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, accion);
        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        return ex;
    }

    // ---------------------------------------------------------------- mover

    @Test
    void seMueveAUnaMesaLibre() {
        assertDoesNotThrow(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, libre(2L)));
    }

    @Test
    void noSeMueveALaMismaMesa() {
        assertThat(falla(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, libre(1L))).getReason())
                .contains("ya está en la Mesa 1");
    }

    @Test
    void noSeMueveAUnaMesaDesactivada() {
        ReglasMesas.Destino apagada = new ReglasMesas.Destino(2L, "Mesa 2", false, null, null);
        falla(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, apagada));
    }

    @Test
    void noSeMueveAUnaMesaOcupadaYSugiereJuntar() {
        ReglasMesas.Destino conCuenta = new ReglasMesas.Destino(2L, "Mesa 2", true, 99L, null);
        assertThat(falla(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, conCuenta)).getReason())
                .contains("Juntar mesas");
        ReglasMesas.Destino unidaAOtra = new ReglasMesas.Destino(2L, "Mesa 2", true, null, 99L);
        falla(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, unidaAOtra));
    }

    @Test
    void noSeMueveAUnaMesaYaUnidaAEstaCuenta() {
        ReglasMesas.Destino unida = new ReglasMesas.Destino(2L, "Mesa 2", true, null, CUENTA);
        assertThat(falla(() -> ReglasMesas.exigirMover(CUENTA, MESA_ACTUAL, unida)).getReason())
                .contains("ya está unida a esta cuenta");
    }

    // --------------------------------------------------------------- juntar

    @Test
    void unaMesaLibreSoloSeUne() {
        assertThat(ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, libre(2L), 0))
                .isEqualTo(ReglasMesas.Juntar.UNIR_MESA_LIBRE);
    }

    @Test
    void unaMesaConCuentaJuntaLasCuentas() {
        ReglasMesas.Destino conCuenta = new ReglasMesas.Destino(2L, "Mesa 2", true, 99L, null);
        assertThat(ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, conCuenta, 0))
                .isEqualTo(ReglasMesas.Juntar.JUNTAR_CUENTAS);
    }

    @Test
    void noSeJuntaConLaMismaMesaNiConUnaYaUnida() {
        falla(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, libre(1L), 0));
        ReglasMesas.Destino unida = new ReglasMesas.Destino(2L, "Mesa 2", true, null, CUENTA);
        falla(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, unida, 1));
    }

    @Test
    void noSeJuntaUnaMesaUnidaAOtraCuenta() {
        ReglasMesas.Destino unidaAOtra = new ReglasMesas.Destino(2L, "Mesa 2", true, null, 99L);
        assertThat(falla(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, unidaAOtra, 0)).getReason())
                .contains("otra cuenta");
    }

    @Test
    void noSeJuntaUnaMesaDesactivada() {
        ReglasMesas.Destino apagada = new ReglasMesas.Destino(2L, "Mesa 2", false, null, null);
        falla(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, apagada, 0));
    }

    @Test
    void hayUnLimiteDeMesasUnidas() {
        falla(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, libre(20L), ReglasMesas.MAX_MESAS_UNIDAS));
        assertDoesNotThrow(() -> ReglasMesas.exigirJuntar(CUENTA, MESA_ACTUAL, libre(20L),
                ReglasMesas.MAX_MESAS_UNIDAS - 1));
    }

    // ------------------------------------------------------ descuento de cuenta

    @Test
    void noSeJuntaSiLaOtraCuentaTieneDescuentoDeCuenta() {
        assertThat(falla(() -> ReglasMesas.exigirSinDescuentoDeCuenta(false, true, true, "Mesa 2")).getReason())
                .contains("Mesa 2");
    }

    @Test
    void noSeJuntaSiEstaTieneDescuentoDeCuentaYLaOtraTienePlatos() {
        falla(() -> ReglasMesas.exigirSinDescuentoDeCuenta(true, false, true, "Mesa 2"));
        // Si la otra cuenta no tiene platos, el descuento de esta no cambia nada.
        assertDoesNotThrow(() -> ReglasMesas.exigirSinDescuentoDeCuenta(true, false, false, "Mesa 2"));
        assertDoesNotThrow(() -> ReglasMesas.exigirSinDescuentoDeCuenta(false, false, true, "Mesa 2"));
    }
}
