package com.yuzu.backend.impresion;

import java.util.List;

public record FormatoRequest(
        Integer anchoMm,
        String letra,
        Integer copias,
        String titulo,
        String mensaje,
        List<String> ocultos) {
}
