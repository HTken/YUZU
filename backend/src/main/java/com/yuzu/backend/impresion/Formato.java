package com.yuzu.backend.impresion;

import java.util.List;

/** Cómo sale un documento. ocultos: los datos que no se imprimen. */
public record Formato(
        String documento,
        int anchoMm,
        String letra,
        int copias,
        String titulo,
        String mensaje,
        List<String> ocultos) {
}
