package com.yuzu.backend.carta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.carta.ReglasCarta.Decision;

class ReglasCartaTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 12, 1, 0);

    @Test
    void soloHayDosAvisos() {
        assertEquals("MOZO", ReglasCarta.tipo(" mozo "));
        assertEquals("CUENTA", ReglasCarta.tipo("CUENTA"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> ReglasCarta.tipo("POSTRE"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertThrows(ResponseStatusException.class, () -> ReglasCarta.tipo(null));
    }

    @Test
    void unAvisoSinAtenderSeMuestraMediaHora() {
        assertTrue(ReglasCarta.vigente(AHORA.minusMinutes(30), AHORA));
        assertFalse(ReglasCarta.vigente(AHORA.minusMinutes(31), AHORA));
    }

    @Test
    void laPrimeraVezSeAvisa() {
        assertEquals(Decision.NUEVA, ReglasCarta.decidir(null, 0, AHORA));
    }

    @Test
    void siVuelveATocarEnseguidaNoSeAvisaDeNuevo() {
        assertEquals(Decision.YA_AVISADO, ReglasCarta.decidir(AHORA.minusSeconds(30), 1, AHORA));
        assertEquals(Decision.YA_AVISADO, ReglasCarta.decidir(AHORA.minusSeconds(119), 1, AHORA));
    }

    @Test
    void siNadieAtendioDespuesDeDosMinutosSeRecuerda() {
        assertEquals(Decision.RECORDAR, ReglasCarta.decidir(AHORA.minusMinutes(2), 1, AHORA));
        // Aunque la mesa ya haya avisado muchas veces: es el mismo aviso, sin atender.
        assertEquals(Decision.RECORDAR, ReglasCarta.decidir(AHORA.minusMinutes(5), 50, AHORA));
    }

    @Test
    void masDeDoceAvisosNuevosEnUnaHoraEsDemasiado() {
        assertEquals(Decision.NUEVA, ReglasCarta.decidir(null, 11, AHORA));
        assertEquals(Decision.DEMASIADAS, ReglasCarta.decidir(null, 12, AHORA));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> ReglasCarta.respuesta("MOZO", Decision.DEMASIADAS));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatusCode());
        assertTrue(e.getReason().contains("haz una seña al personal"));
    }

    @Test
    void loQueVenElComensalYElPersonal() {
        assertEquals("Listo, ya avisamos al personal. En un momento te atienden.",
                ReglasCarta.respuesta("MOZO", Decision.NUEVA));
        assertEquals("Listo, ya pedimos tu cuenta. En un momento te la traen.",
                ReglasCarta.respuesta("CUENTA", Decision.RECORDAR));
        assertEquals("Ya avisamos hace un momento. En breve te atienden.",
                ReglasCarta.respuesta("CUENTA", Decision.YA_AVISADO));
        assertEquals("Mesa 3 llama al mozo", ReglasCarta.texto("MOZO", "Mesa 3"));
        assertEquals("Terraza 2 pide la cuenta", ReglasCarta.texto("CUENTA", "Terraza 2"));
    }
}
