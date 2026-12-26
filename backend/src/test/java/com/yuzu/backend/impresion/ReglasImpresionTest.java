package com.yuzu.backend.impresion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasImpresionTest {

    @Test
    void laPrecuentaNecesitaUnaComandaEnviadaYNadaPendiente() {
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.exigirPrecuenta(false, false));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.exigirPrecuenta(false, true));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.exigirPrecuenta(true, true));
        ReglasImpresion.exigirPrecuenta(true, false);
    }

    @Test
    void elFormatoSoloAceptaValoresQueExisten() {
        assertEquals(58, ReglasImpresion.ancho(58));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.ancho(72));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.ancho(null));
        assertEquals(3, ReglasImpresion.copias(3));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.copias(0));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.copias(4));
        assertEquals("MUY_GRANDE", ReglasImpresion.letra("MUY_GRANDE"));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.letra("enorme"));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.documento("FACTURA"));
    }

    @Test
    void losDatosOcultosSeLimpianYCadaDocumentoTieneLosSuyos() {
        assertEquals(List.of("MOZO", "HORA"),
                ReglasImpresion.ocultos("COMANDA", List.of("HORA", "RUC", "MOZO", "MOZO", "<b>")));
        assertEquals(List.of("LOGO", "PRECIO_UNITARIO"),
                ReglasImpresion.ocultos("PRECUENTA", List.of("PRECIO_UNITARIO", "LOGO", "PUNTOS")));
        assertEquals(List.of(), ReglasImpresion.ocultos("TICKET", null));
    }

    @Test
    void cadaDocumentoTieneSusSeccionesEnGrandeONegrita() {
        assertEquals(List.of("CABECERA_GRANDE", "NOTAS_NEGRITA"),
                ReglasImpresion.estilos("COMANDA", List.of("NOTAS_NEGRITA", "TOTAL_GRANDE", "CABECERA_GRANDE", "X")));
        assertEquals(List.of("TOTAL_GRANDE"),
                ReglasImpresion.estilos("TICKET", List.of("CABECERA_GRANDE", "TOTAL_GRANDE")));
    }

    @Test
    void elIgvEsOpcionalYConUnDecimalComoMucho() {
        assertNull(ReglasImpresion.igv(null));
        assertNull(ReglasImpresion.igv(BigDecimal.ZERO));
        assertEquals(new BigDecimal("18.0"), ReglasImpresion.igv(new BigDecimal("18")));
        assertEquals(new BigDecimal("10.5"), ReglasImpresion.igv(new BigDecimal("10.50")));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.igv(new BigDecimal("-1")));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.igv(new BigDecimal("26")));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.igv(new BigDecimal("10.55")));
    }

    @Test
    void losTextosVaciosSeGuardanComoSinDato() {
        assertNull(ReglasImpresion.texto("   ", 40, "El título"));
        assertEquals("Nota de venta", ReglasImpresion.texto("  Nota de venta ", 40, "El título"));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.texto("x".repeat(41), 40, "El título"));
    }

    @Test
    void elAreaNecesitaNombreYNoPuedeLlamarseCocina() {
        assertEquals("Bar de jugos", ReglasImpresion.nombreArea("  Bar   de jugos "));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.nombreArea(" "));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.nombreArea("COCINA"));
        assertThrows(ResponseStatusException.class, () -> ReglasImpresion.nombreArea("a".repeat(31)));
    }
}
