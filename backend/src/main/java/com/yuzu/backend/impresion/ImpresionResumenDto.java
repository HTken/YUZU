package com.yuzu.backend.impresion;

import java.util.List;

/** Una comanda de la cuenta, para verla y reimprimirla. */
public record ImpresionResumenDto(
        Long id,
        String tipo,
        Integer numero,
        long areaId,
        String area,
        String creadoEn,
        String creadoPor,
        List<LineaComanda> items) {
}
