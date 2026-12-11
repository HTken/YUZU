package com.yuzu.backend.carta;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasFotosTest {

    @Test
    void achicaSinDeformarYNuncaAgranda() {
        assertArrayEquals(new int[] {900, 675}, ReglasFotos.medidas(4000, 3000, 900));
        assertArrayEquals(new int[] {506, 900}, ReglasFotos.medidas(2250, 4000, 900));
        assertArrayEquals(new int[] {900, 900}, ReglasFotos.medidas(1200, 1200, 900));
        assertArrayEquals(new int[] {640, 480}, ReglasFotos.medidas(640, 480, 900));
        assertArrayEquals(new int[] {900, 1}, ReglasFotos.medidas(9000, 3, 900));
    }

    @Test
    void lasFotosMuyGrandesSeLeenDeAPocos() {
        assertEquals(1, ReglasFotos.submuestreo(1600, 1200, 900));
        assertEquals(2, ReglasFotos.submuestreo(4000, 3000, 900));
        assertEquals(4, ReglasFotos.submuestreo(8000, 6000, 900));
    }

    @Test
    void pesoYTamanoPermitidos() {
        ReglasFotos.exigirPeso(1);
        ReglasFotos.exigirPeso(8L * 1024 * 1024);
        assertTrue(assertThrows(ResponseStatusException.class, () -> ReglasFotos.exigirPeso(0)).getReason()
                .contains("Elige una foto"));
        assertTrue(assertThrows(ResponseStatusException.class, () -> ReglasFotos.exigirPeso(8L * 1024 * 1024 + 1))
                .getReason().contains("máximo 8 MB"));
        ReglasFotos.exigirPixeles(8000, 6000);
        assertTrue(assertThrows(ResponseStatusException.class, () -> ReglasFotos.exigirPixeles(10000, 10000))
                .getReason().contains("50 megapíxeles"));
    }

    @Test
    void laClaveDeUnaFoto() {
        assertTrue(ReglasFotos.claveValida("0123456789abcdef0123456789abcdef"));
        assertFalse(ReglasFotos.claveValida("0123456789ABCDEF0123456789abcdef"));
        assertFalse(ReglasFotos.claveValida("../../etc/passwd"));
        assertFalse(ReglasFotos.claveValida(null));
    }
}
