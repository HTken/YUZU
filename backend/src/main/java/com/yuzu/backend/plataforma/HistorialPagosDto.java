package com.yuzu.backend.plataforma;

import java.util.List;

/** Los pagos de un restaurante y lo que se cambió a mano, lo más nuevo primero. */
public record HistorialPagosDto(List<PagoConsolaDto> pagos, List<CambioConsolaDto> cambios) {
}
