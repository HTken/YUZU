package com.yuzu.backend.envivo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.yuzu.backend.envivo.ReglasEnVivo.PlatoListo;

class ReglasEnVivoTest {

    @Test
    void unCambioEnUnaCuentaActualizaLasMesasYLaCocina() {
        assertEquals(List.of("PEDIDOS", "COCINA", "IMPRESION"), ReglasEnVivo.temas("POST", "/api/pedidos/12/enviar", 200));
        assertEquals(List.of("PEDIDOS", "COCINA", "IMPRESION"), ReglasEnVivo.temas("delete", "/api/pedidos/12/items/3", 204));
        assertEquals(List.of("PEDIDOS", "COCINA", "IMPRESION"), ReglasEnVivo.temas("POST", "/api/pedidos/llevar", 200));
    }

    @Test
    void cocinaActualizaSuPantallaYLasMesas() {
        assertEquals(List.of("COCINA", "PEDIDOS"), ReglasEnVivo.temas("POST", "/api/cocina/listo", 200));
        assertEquals(List.of("IMPRESION"), ReglasEnVivo.temas("POST", "/api/impresiones/7/reimprimir", 201));
        assertEquals(List.of(), ReglasEnVivo.temas("POST", "/api/impresiones/7/tomar", 204));
    }

    @Test
    void unCobroActualizaLaCajaYLasMesas() {
        assertEquals(List.of("CAJA", "PEDIDOS"), ReglasEnVivo.temas("POST", "/api/caja/pedidos/5/cobrar", 200));
        assertEquals(List.of("CAJA", "PEDIDOS"), ReglasEnVivo.temas("POST", "/api/caja/ventas/9/anular", 200));
    }

    @Test
    void cambiarMesasOSalonesActualizaElMapa() {
        assertEquals(List.of("PEDIDOS"), ReglasEnVivo.temas("PUT", "/api/mesas/4", 200));
        assertEquals(List.of("PEDIDOS"), ReglasEnVivo.temas("POST", "/api/salones", 201));
    }

    @Test
    void unaReservaActualizaLasReservasYElMapa() {
        assertEquals(List.of("RESERVAS", "PEDIDOS"), ReglasEnVivo.temas("POST", "/api/reservas", 200));
        assertEquals(List.of("RESERVAS", "PEDIDOS"), ReglasEnVivo.temas("POST", "/api/reservas/4/llego", 200));
        assertTrue(ReglasEnVivo.temas("GET", "/api/reservas/mapa", 200).isEmpty());
    }

    @Test
    void unPagoAUnProveedorActualizaLaCaja() {
        assertEquals(List.of("CAJA"), ReglasEnVivo.temas("POST", "/api/compras/7/pagos", 200));
        assertTrue(ReglasEnVivo.temas("POST", "/api/proveedores", 200).isEmpty());
    }

    @Test
    void atenderUnaLlamadaActualizaLosAvisos() {
        assertEquals(List.of("LLAMADAS"), ReglasEnVivo.temas("POST", "/api/llamadas/3/atender", 200));
        // La carta pública no tiene sesión: sus llamadas se avisan aparte (ver AvisosEnVivo).
        assertTrue(ReglasEnVivo.temas("POST", "/api/carta/abc/llamar", 200).isEmpty());
    }

    @Test
    void lasConsultasNoAvisanANadie() {
        assertTrue(ReglasEnVivo.temas("GET", "/api/pedidos/abiertos", 200).isEmpty());
        assertTrue(ReglasEnVivo.temas("OPTIONS", "/api/pedidos/1", 200).isEmpty());
        assertTrue(ReglasEnVivo.temas("HEAD", "/api/cocina", 200).isEmpty());
    }

    @Test
    void unaPeticionQueFallaNoAvisaANadie() {
        assertTrue(ReglasEnVivo.temas("POST", "/api/pedidos/12/enviar", 400).isEmpty());
        assertTrue(ReglasEnVivo.temas("POST", "/api/caja/pedidos/5/cobrar", 409).isEmpty());
        assertTrue(ReglasEnVivo.temas("POST", "/api/cocina/listo", 500).isEmpty());
    }

    @Test
    void loQueNoSeVeEnVivoNoAvisa() {
        assertTrue(ReglasEnVivo.temas("POST", "/api/clientes", 200).isEmpty());
        assertTrue(ReglasEnVivo.temas("PUT", "/api/negocio", 200).isEmpty());
        assertTrue(ReglasEnVivo.temas("POST", "/api/auth/login", 200).isEmpty());
        // Que empiece parecido no basta: tiene que ser esa sección de la API.
        assertTrue(ReglasEnVivo.temas("POST", "/api/pedidosx", 200).isEmpty());
        assertTrue(ReglasEnVivo.temas(null, "/api/pedidos", 200).isEmpty());
    }

    @Test
    void sumaLasUnidadesListasDeCadaCuentaEnOrden() {
        Map<Long, Integer> porCuenta = ReglasEnVivo.unidadesPorCuenta(List.of(
                new PlatoListo(7L, 2), new PlatoListo(3L, 1), new PlatoListo(7L, 1), new PlatoListo(null, 4),
                new PlatoListo(3L, 0)));
        assertEquals(List.of(7L, 3L), List.copyOf(porCuenta.keySet()));
        assertEquals(3, porCuenta.get(7L));
        assertEquals(1, porCuenta.get(3L));
    }

    @Test
    void seAvisaAlMozoSoloSiSeSabeQuienEsYNoFueElMismo() {
        assertTrue(ReglasEnVivo.avisarAlMozo(5L, 9L));
        assertFalse(ReglasEnVivo.avisarAlMozo(5L, 5L));
        assertFalse(ReglasEnVivo.avisarAlMozo(null, 9L));
    }
}
