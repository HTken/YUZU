package com.yuzu.backend.mesa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CodigosQrTest {

    @Test
    void cadaCodigoEsDistintoYTieneSuForma() {
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String codigo = CodigosQr.nuevo();
            assertEquals(20, codigo.length());
            assertTrue(CodigosQr.valido(codigo), codigo);
            assertTrue(vistos.add(codigo), "se repitió un código: " + codigo);
        }
    }

    @Test
    void reconoceLoQueNoEsUnCodigo() {
        assertFalse(CodigosQr.valido(null));
        assertFalse(CodigosQr.valido("abc"));
        assertFalse(CodigosQr.valido("ABCDEFGHIJ0123456789"));
        assertFalse(CodigosQr.valido("abcdefghij012345678/"));
        assertFalse(CodigosQr.valido("abcdefghij0123456789a"));
    }
}
