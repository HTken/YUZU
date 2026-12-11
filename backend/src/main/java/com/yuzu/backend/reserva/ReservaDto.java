package com.yuzu.backend.reserva;

import java.util.List;

/**
 * Una reserva. Las fechas en UTC (2026-12-13T01:00:00Z). {@code estado} es el que se muestra: una pendiente cuya hora
 * pasó hace más de 15 minutos llega como NO_LLEGO. {@code enElMapa}: si ahora mismo su mesa se ve "Reservada".
 */
public record ReservaDto(
        Long id,
        String fechaHora,
        int personas,
        String nombre,
        String telefono,
        ClienteDeReservaDto cliente,
        String nota,
        String estado,
        boolean enElMapa,
        List<MesaDeReservaDto> mesas,
        Long pedidoId,
        String llegoEn,
        String creadaPor,
        String creadaEn,
        String actualizadaPor) {
}
