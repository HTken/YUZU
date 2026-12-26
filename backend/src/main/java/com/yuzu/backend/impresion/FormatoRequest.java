package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;

public record FormatoRequest(
        Integer anchoMm,
        String letra,
        Integer copias,
        String titulo,
        String mensaje,
        List<String> ocultos,
        /** Solo la comanda. Si no se envía, se conserva. */
        Boolean automatica,
        /** Si no se envían, se conservan. */
        List<String> estilos,
        /** 0 o nada: no se desglosa el IGV. */
        BigDecimal igv) {
}
