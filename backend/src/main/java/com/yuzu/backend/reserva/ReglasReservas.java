package com.yuzu.backend.reserva;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas de las reservas, sin base de datos para poder probarlas solas. Todas las fechas son {@code LocalDateTime}
 * en UTC (como en el resto del sistema); los textos para la persona se muestran en hora de Lima.
 */
final class ReglasReservas {

    static final String PENDIENTE = "PENDIENTE";
    static final String LLEGO = "LLEGO";
    static final String CANCELADA = "CANCELADA";
    static final String NO_LLEGO = "NO_LLEGO";

    static final ZoneId LIMA = ZoneId.of("America/Lima");

    /** Desde cuánto antes de la hora la mesa se ve "Reservada" en el mapa. */
    static final Duration ANTES_EN_EL_MAPA = Duration.ofHours(1);
    /** Cuánto se espera al cliente: pasado esto, la reserva se ve como "No llegó" y la mesa deja de verse reservada. */
    static final Duration TOLERANCIA = Duration.ofMinutes(15);
    /** Dos reservas de la misma mesa tienen que estar separadas por al menos esto (lo que dura una comida). */
    static final Duration SEPARACION = Duration.ofHours(2);
    /** Hasta cuánto después de la hora se puede marcar "Llegó" (si llega tarde). */
    static final Duration LLEGADA_TARDE_MAXIMA = Duration.ofHours(6);
    /** Desde cuánto antes de la hora se puede marcar "Llegó" (si llega temprano). */
    static final Duration LLEGADA_TEMPRANA_MAXIMA = Duration.ofHours(3);
    /** Al crear o cambiar la hora: se acepta una hora que pasó hace poco (alguien que avisa justo al llegar). */
    static final Duration MARGEN_HORA_PASADA = Duration.ofMinutes(5);
    static final int DIAS_MAXIMO_ADELANTE = 365;

    static final int PERSONAS_MAXIMO = 200;
    static final int MESAS_MAXIMO = 10;
    static final int NOMBRE_MAXIMO = 100;
    static final int NOTA_MAXIMO = 200;

    private ReglasReservas() {
    }

    /** Los datos de una reserva, ya limpios y revisados. */
    record Datos(LocalDateTime fechaHora, int personas, String nombre, String telefono, String nota,
                 List<Long> mesaIds) {
    }

    /**
     * Revisa los datos de una reserva nueva o editada. {@code revisarHora} es false cuando se edita una reserva sin
     * cambiarle la hora (así se puede corregir el teléfono de una reserva cuya hora ya está cerca o pasó).
     */
    static Datos datos(String fechaHora, Integer personas, String nombre, String telefono, String nota,
                       List<Long> mesaIds, LocalDateTime ahora, boolean revisarHora) {
        LocalDateTime cuando = fechaHora(fechaHora);
        if (revisarHora) {
            exigirHoraValida(cuando, ahora);
        }
        if (personas == null || personas < 1) {
            throw malo("Indica para cuántas personas es la reserva");
        }
        if (personas > PERSONAS_MAXIMO) {
            throw malo("Una reserva puede ser de hasta " + PERSONAS_MAXIMO + " personas");
        }
        String nombreLimpio = limpiar(nombre);
        if (nombreLimpio == null || nombreLimpio.length() < 2) {
            throw malo("Escribe a nombre de quién es la reserva");
        }
        if (nombreLimpio.length() > NOMBRE_MAXIMO) {
            throw malo("El nombre puede tener hasta " + NOMBRE_MAXIMO + " letras");
        }
        String notaLimpia = limpiar(nota);
        if (notaLimpia != null && notaLimpia.length() > NOTA_MAXIMO) {
            throw malo("La nota puede tener hasta " + NOTA_MAXIMO + " letras");
        }
        return new Datos(cuando, personas, nombreLimpio, telefono(telefono), notaLimpia, mesas(mesaIds));
    }

    /** El día y la hora tal como los manda el navegador (por ejemplo 2026-12-12T01:00:00.000Z), pasados a UTC. */
    static LocalDateTime fechaHora(String texto) {
        if (texto == null || texto.isBlank()) {
            throw malo("Indica el día y la hora de la reserva");
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(texto.trim()), ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            try {
                return OffsetDateTime.parse(texto.trim()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
            } catch (DateTimeParseException otro) {
                throw malo("El día o la hora de la reserva no son válidos");
            }
        }
    }

    static void exigirHoraValida(LocalDateTime cuando, LocalDateTime ahora) {
        if (cuando.isBefore(ahora.minus(MARGEN_HORA_PASADA))) {
            throw malo("Esa hora ya pasó. Revisa el día y la hora de la reserva.");
        }
        if (cuando.isAfter(ahora.plusDays(DIAS_MAXIMO_ADELANTE))) {
            throw malo("Las reservas se toman con hasta un año de anticipación");
        }
    }

    /** Teléfono opcional: entre 7 y 12 números (se quitan espacios, guiones, paréntesis y el "+"). */
    static String telefono(String texto) {
        String limpio = texto == null ? "" : texto.replaceAll("[\\s\\-()+.]", "");
        if (limpio.isEmpty()) {
            return null;
        }
        if (!limpio.matches("\\d{7,12}")) {
            throw malo("El teléfono debe tener entre 7 y 12 números");
        }
        return limpio;
    }

    /** Las mesas elegidas, sin repetir y en el orden en que se eligieron (la primera es la principal). */
    static List<Long> mesas(List<Long> mesaIds) {
        if (mesaIds == null) {
            return List.of();
        }
        Set<Long> sinRepetir = new LinkedHashSet<>();
        for (Long id : mesaIds) {
            if (id != null) {
                sinRepetir.add(id);
            }
        }
        if (sinRepetir.size() > MESAS_MAXIMO) {
            throw malo("Una reserva puede ocupar hasta " + MESAS_MAXIMO + " mesas");
        }
        return new ArrayList<>(sinRepetir);
    }

    /** El estado que se muestra: una reserva pendiente cuya hora pasó hace más de 15 minutos se ve como "No llegó". */
    static String estadoEfectivo(String estado, LocalDateTime fechaHora, LocalDateTime ahora) {
        if (PENDIENTE.equals(estado) && ahora.isAfter(fechaHora.plus(TOLERANCIA))) {
            return NO_LLEGO;
        }
        return estado;
    }

    /** Si la mesa se ve "Reservada" en el mapa: desde 1 hora antes hasta 15 minutos después, mientras siga pendiente. */
    static boolean enElMapa(String estado, LocalDateTime fechaHora, LocalDateTime ahora) {
        return PENDIENTE.equals(estado)
                && !ahora.isBefore(fechaHora.minus(ANTES_EN_EL_MAPA))
                && !ahora.isAfter(fechaHora.plus(TOLERANCIA));
    }

    /** Si dos reservas de la misma mesa están demasiado cerca (menos de 2 horas entre una y otra). */
    static boolean chocan(LocalDateTime una, LocalDateTime otra) {
        return Duration.between(una, otra).abs().compareTo(SEPARACION) < 0;
    }

    static ResponseStatusException choque(String mesa, LocalDateTime otraHora, String otroNombre, int otrasPersonas) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "La " + mesa + " ya está reservada a las "
                + horaLima(otraHora) + " del " + fechaLima(otraHora) + " (" + otroNombre + ", "
                + personas(otrasPersonas) + "). Entre dos reservas de la misma mesa tiene que haber 2 horas: elige "
                + "otra mesa u otra hora.");
    }

    /** Solo se edita una reserva que sigue pendiente. */
    static void exigirEditable(String estadoEfectivo) {
        if (!PENDIENTE.equals(estadoEfectivo)) {
            throw conflicto("Esta reserva ya está " + nombreEstado(estadoEfectivo).toLowerCase(Locale.ROOT)
                    + ": ya no se puede cambiar.");
        }
    }

    /** Cancelar, marcar "No llegó" o volver a dejarla pendiente. */
    static void exigirCambio(String estadoGuardado, String destino, LocalDateTime fechaHora, LocalDateTime ahora) {
        String efectivo = estadoEfectivo(estadoGuardado, fechaHora, ahora);
        if (LLEGO.equals(estadoGuardado)) {
            throw conflicto("El cliente ya llegó y tiene su cuenta abierta: esta reserva ya no se puede cambiar.");
        }
        switch (destino == null ? "" : destino) {
            case CANCELADA -> {
                if (!PENDIENTE.equals(efectivo)) {
                    throw conflicto("Solo se cancela una reserva pendiente. Esta ya está "
                            + nombreEstado(efectivo).toLowerCase(Locale.ROOT) + ".");
                }
            }
            case NO_LLEGO -> {
                if (!PENDIENTE.equals(estadoGuardado)) {
                    throw conflicto("Esta reserva ya está " + nombreEstado(efectivo).toLowerCase(Locale.ROOT) + ".");
                }
            }
            case PENDIENTE -> {
                if (PENDIENTE.equals(efectivo)) {
                    throw conflicto("Esta reserva ya está pendiente.");
                }
                if (ahora.isAfter(fechaHora.plus(TOLERANCIA))) {
                    throw conflicto("Ya pasó la hora de esta reserva. Si el cliente llegó, usa «Llegó»; si quiere venir "
                            + "otro día, crea una reserva nueva.");
                }
            }
            default -> throw malo("Ese cambio de estado no existe");
        }
    }

    /** "Llegó": desde 3 horas antes hasta 6 horas después, si estaba pendiente o se marcó que no llegó. */
    static void exigirLlegada(String estadoGuardado, LocalDateTime fechaHora, LocalDateTime ahora) {
        if (LLEGO.equals(estadoGuardado)) {
            throw conflicto("Este cliente ya llegó: su cuenta ya está abierta.");
        }
        if (CANCELADA.equals(estadoGuardado)) {
            throw conflicto("Esta reserva está cancelada. Vuelve a dejarla pendiente o crea una nueva.");
        }
        if (ahora.isBefore(fechaHora.minus(LLEGADA_TEMPRANA_MAXIMA))) {
            throw conflicto("Esta reserva es para el " + fechaLima(fechaHora) + " a las " + horaLima(fechaHora)
                    + ". Todavía falta mucho: revisa que sea la reserva correcta.");
        }
        if (ahora.isAfter(fechaHora.plus(LLEGADA_TARDE_MAXIMA))) {
            throw conflicto("Esta reserva era para el " + fechaLima(fechaHora) + " a las " + horaLima(fechaHora)
                    + " y ya pasó. Abre la mesa normalmente desde el mapa.");
        }
    }

    /** El día (de Lima) que se pide en la lista, por ejemplo "2026-12-12". Vacío = hoy. */
    static LocalDate dia(String texto, LocalDateTime ahora) {
        if (texto == null || texto.isBlank()) {
            return enLima(ahora).toLocalDate();
        }
        try {
            return LocalDate.parse(texto.trim());
        } catch (DateTimeParseException e) {
            throw malo("La fecha debe tener el formato año-mes-día, por ejemplo 2026-12-12");
        }
    }

    /** Desde y hasta (en UTC) de un día de Lima: [00:00, 00:00 del día siguiente). */
    static LocalDateTime inicioDelDia(LocalDate dia) {
        return dia.atStartOfDay(LIMA).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    static LocalDateTime finDelDia(LocalDate dia) {
        return inicioDelDia(dia.plusDays(1));
    }

    /** "8:00 pm" en hora de Lima. */
    static String horaLima(LocalDateTime utc) {
        ZonedDateTime lima = enLima(utc);
        int hora = lima.getHour() % 12 == 0 ? 12 : lima.getHour() % 12;
        return hora + ":" + String.format("%02d", lima.getMinute()) + (lima.getHour() < 12 ? " am" : " pm");
    }

    /** "12/12" en hora de Lima. */
    static String fechaLima(LocalDateTime utc) {
        ZonedDateTime lima = enLima(utc);
        return String.format("%02d/%02d", lima.getDayOfMonth(), lima.getMonthValue());
    }

    static String personas(int personas) {
        return personas + (personas == 1 ? " persona" : " personas");
    }

    static String nombreEstado(String estado) {
        return switch (estado) {
            case PENDIENTE -> "Pendiente";
            case LLEGO -> "Llegó";
            case CANCELADA -> "Cancelada";
            case NO_LLEGO -> "No llegó";
            default -> estado;
        };
    }

    private static ZonedDateTime enLima(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(LIMA);
    }

    private static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    private static ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }
}
