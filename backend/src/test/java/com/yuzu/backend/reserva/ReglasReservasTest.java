package com.yuzu.backend.reserva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ReglasReservasTest {

    /** 12/12 a las 8:00 pm en Lima = 13/12 a la 1:00 am en UTC. */
    private static final LocalDateTime OCHO_PM = LocalDateTime.of(2026, 12, 13, 1, 0);
    private static final String OCHO_PM_ISO = "2026-12-13T01:00:00.000Z";
    /** Ahora: 12/12 a las 3:00 pm en Lima. */
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 12, 20, 0);

    private static String error(HttpStatus estado, Executable accion) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, accion);
        assertEquals(estado, e.getStatusCode());
        return e.getReason();
    }

    private static ReglasReservas.Datos datos(String fecha, Integer personas, String nombre, String telefono,
                                              String nota, List<Long> mesas) {
        return ReglasReservas.datos(fecha, personas, nombre, telefono, nota, mesas, AHORA, true);
    }

    // -------------------------------------------------------------------- datos

    @Test
    void leeLaHoraQueMandaElNavegador() {
        assertEquals(OCHO_PM, ReglasReservas.fechaHora(OCHO_PM_ISO));
        assertEquals(OCHO_PM, ReglasReservas.fechaHora("2026-12-12T20:00:00-05:00"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasReservas.fechaHora(" ")).contains("día y la hora"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasReservas.fechaHora("mañana")).contains("no son válidos"));
    }

    @Test
    void limpiaLosDatosDeUnaReservaValida() {
        ReglasReservas.Datos d = datos(OCHO_PM_ISO, 4, "  Juan   Pérez ", "+51 987-654-321", "  cumpleaños ",
                Arrays.asList(3L, 4L, 3L, null));
        assertEquals(OCHO_PM, d.fechaHora());
        assertEquals(4, d.personas());
        assertEquals("Juan Pérez", d.nombre());
        assertEquals("51987654321", d.telefono());
        assertEquals("cumpleaños", d.nota());
        assertEquals(List.of(3L, 4L), d.mesaIds());
    }

    @Test
    void telefonoNotaYMesasSonOpcionales() {
        ReglasReservas.Datos d = datos(OCHO_PM_ISO, 2, "Ana", "  ", null, null);
        assertNull(d.telefono());
        assertNull(d.nota());
        assertTrue(d.mesaIds().isEmpty());
    }

    @Test
    void noAceptaDatosMalos() {
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, null, "Ana", null, null, null))
                .contains("cuántas personas"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 0, "Ana", null, null, null))
                .contains("cuántas personas"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 201, "Ana", null, null, null))
                .contains("200 personas"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 2, " A ", null, null, null))
                .contains("a nombre de quién"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 2, "Ana", "12345", null, null))
                .contains("entre 7 y 12 números"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 2, "Ana", null, "x".repeat(201), null))
                .contains("200 letras"));
        List<Long> once = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L);
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos(OCHO_PM_ISO, 2, "Ana", null, null, once))
                .contains("hasta 10 mesas"));
    }

    @Test
    void laHoraNoPuedeHaberPasadoNiSerDeAquiAMasDeUnAnio() {
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos("2026-12-12T19:50:00Z", 2, "Ana", null, null, null))
                .contains("ya pasó"));
        // Unos minutos antes sí (alguien que avisa justo al llegar).
        datos("2026-12-12T19:56:00Z", 2, "Ana", null, null, null);
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> datos("2027-12-13T20:00:00Z", 2, "Ana", null, null, null))
                .contains("un año"));
        // Al editar sin cambiar la hora no se revisa (se puede corregir el teléfono a último momento).
        ReglasReservas.datos("2026-12-12T18:00:00Z", 2, "Ana", null, null, null, AHORA, false);
    }

    // ---------------------------------------------------- estado, mapa y choques

    @Test
    void unaPendienteSeVeComoNoLlegoPasados15Minutos() {
        assertEquals("PENDIENTE", ReglasReservas.estadoEfectivo("PENDIENTE", OCHO_PM, OCHO_PM.plusMinutes(15)));
        assertEquals("NO_LLEGO", ReglasReservas.estadoEfectivo("PENDIENTE", OCHO_PM, OCHO_PM.plusMinutes(16)));
        assertEquals("CANCELADA", ReglasReservas.estadoEfectivo("CANCELADA", OCHO_PM, OCHO_PM.plusHours(5)));
        assertEquals("LLEGO", ReglasReservas.estadoEfectivo("LLEGO", OCHO_PM, OCHO_PM.plusHours(5)));
    }

    @Test
    void seVeEnElMapaDesdeUnaHoraAntesHasta15MinutosDespues() {
        assertFalse(ReglasReservas.enElMapa("PENDIENTE", OCHO_PM, OCHO_PM.minusMinutes(61)));
        assertTrue(ReglasReservas.enElMapa("PENDIENTE", OCHO_PM, OCHO_PM.minusMinutes(60)));
        assertTrue(ReglasReservas.enElMapa("PENDIENTE", OCHO_PM, OCHO_PM.plusMinutes(15)));
        assertFalse(ReglasReservas.enElMapa("PENDIENTE", OCHO_PM, OCHO_PM.plusMinutes(16)));
        assertFalse(ReglasReservas.enElMapa("CANCELADA", OCHO_PM, OCHO_PM));
        assertFalse(ReglasReservas.enElMapa("LLEGO", OCHO_PM, OCHO_PM));
    }

    @Test
    void dosReservasDeLaMismaMesaChocanSiHayMenosDeDosHoras() {
        assertTrue(ReglasReservas.chocan(OCHO_PM, OCHO_PM));
        assertTrue(ReglasReservas.chocan(OCHO_PM, OCHO_PM.plusMinutes(119)));
        assertTrue(ReglasReservas.chocan(OCHO_PM, OCHO_PM.minusMinutes(119)));
        assertFalse(ReglasReservas.chocan(OCHO_PM, OCHO_PM.plusHours(2)));
        assertFalse(ReglasReservas.chocan(OCHO_PM, OCHO_PM.minusHours(3)));

        String mensaje = ReglasReservas.choque("Mesa 3", OCHO_PM, "María", 2).getReason();
        assertEquals("La Mesa 3 ya está reservada a las 8:00 pm del 12/12 (María, 2 personas). Entre dos reservas de "
                + "la misma mesa tiene que haber 2 horas: elige otra mesa u otra hora.", mensaje);
    }

    // ----------------------------------------------------------- cambios de estado

    @Test
    void soloSeEditaUnaReservaPendiente() {
        ReglasReservas.exigirEditable("PENDIENTE");
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirEditable("LLEGO")).contains("llegó"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirEditable("NO_LLEGO")).contains("no llegó"));
    }

    @Test
    void cancelarMarcarNoLlegoYRecuperar() {
        ReglasReservas.exigirCambio("PENDIENTE", "CANCELADA", OCHO_PM, AHORA);
        ReglasReservas.exigirCambio("PENDIENTE", "NO_LLEGO", OCHO_PM, OCHO_PM.plusMinutes(5));
        // Si pasó la tolerancia ya se ve "No llegó": se puede dejar marcado así, pero no cancelar.
        ReglasReservas.exigirCambio("PENDIENTE", "NO_LLEGO", OCHO_PM, OCHO_PM.plusHours(1));
        assertTrue(error(HttpStatus.CONFLICT,
                () -> ReglasReservas.exigirCambio("PENDIENTE", "CANCELADA", OCHO_PM, OCHO_PM.plusHours(1)))
                .contains("Solo se cancela una reserva pendiente"));
        // Recuperar una cancelada, mientras no pase su hora.
        ReglasReservas.exigirCambio("CANCELADA", "PENDIENTE", OCHO_PM, AHORA);
        assertTrue(error(HttpStatus.CONFLICT,
                () -> ReglasReservas.exigirCambio("CANCELADA", "PENDIENTE", OCHO_PM, OCHO_PM.plusMinutes(20)))
                .contains("Ya pasó la hora"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirCambio("PENDIENTE", "PENDIENTE", OCHO_PM, AHORA))
                .contains("ya está pendiente"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirCambio("LLEGO", "CANCELADA", OCHO_PM, AHORA))
                .contains("ya llegó"));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasReservas.exigirCambio("PENDIENTE", "BORRAR", OCHO_PM, AHORA))
                .contains("no existe"));
    }

    @Test
    void llegoDesdeTresHorasAntesHastaSeisDespues() {
        ReglasReservas.exigirLlegada("PENDIENTE", OCHO_PM, OCHO_PM.minusHours(3));
        ReglasReservas.exigirLlegada("PENDIENTE", OCHO_PM, OCHO_PM.plusHours(2));
        // Llega tarde aunque se marcó que no llegó.
        ReglasReservas.exigirLlegada("NO_LLEGO", OCHO_PM, OCHO_PM.plusMinutes(40));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirLlegada("PENDIENTE", OCHO_PM,
                OCHO_PM.minusHours(4))).contains("Todavía falta mucho"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirLlegada("PENDIENTE", OCHO_PM,
                OCHO_PM.plusHours(7))).contains("ya pasó"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirLlegada("CANCELADA", OCHO_PM, OCHO_PM))
                .contains("cancelada"));
        assertTrue(error(HttpStatus.CONFLICT, () -> ReglasReservas.exigirLlegada("LLEGO", OCHO_PM, OCHO_PM))
                .contains("ya llegó"));
    }

    // ------------------------------------------------------------- días y horas

    @Test
    void elDiaDeLimaEnUtc() {
        LocalDate dia = LocalDate.of(2026, 12, 12);
        assertEquals(LocalDateTime.of(2026, 12, 12, 5, 0), ReglasReservas.inicioDelDia(dia));
        assertEquals(LocalDateTime.of(2026, 12, 13, 5, 0), ReglasReservas.finDelDia(dia));
        // 13/12 a las 3:00 am UTC todavía es 12/12 en Lima.
        assertEquals(dia, ReglasReservas.dia(null, LocalDateTime.of(2026, 12, 13, 3, 0)));
        assertEquals(LocalDate.of(2026, 12, 24), ReglasReservas.dia("2026-12-24", AHORA));
        assertTrue(error(HttpStatus.BAD_REQUEST, () -> ReglasReservas.dia("24/12/2026", AHORA)).contains("año-mes-día"));
    }

    @Test
    void horasEnLimaParaLosMensajes() {
        assertEquals("8:00 pm", ReglasReservas.horaLima(OCHO_PM));
        assertEquals("12/12", ReglasReservas.fechaLima(OCHO_PM));
        assertEquals("12:05 pm", ReglasReservas.horaLima(LocalDateTime.of(2026, 12, 12, 17, 5)));
        assertEquals("12:30 am", ReglasReservas.horaLima(LocalDateTime.of(2026, 12, 12, 5, 30)));
        assertEquals("1 persona", ReglasReservas.personas(1));
    }
}
