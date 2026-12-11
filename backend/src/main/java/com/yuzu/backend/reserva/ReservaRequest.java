package com.yuzu.backend.reserva;

import java.util.List;

/**
 * Crear o cambiar una reserva. {@code fechaHora} en ISO con zona (por ejemplo 2026-12-13T01:00:00.000Z, que en Lima son
 * las 8:00 pm del 12/12). {@code mesaIds} puede ir vacío: la mesa se elige al llegar. Las reglas, en ReglasReservas.
 */
public record ReservaRequest(String fechaHora, Integer personas, String nombre, String telefono, Long clienteId,
                             String nota, List<Long> mesaIds) {
}
