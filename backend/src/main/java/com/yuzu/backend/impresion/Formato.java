package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cómo sale un documento. ocultos: los datos que no se imprimen. automatica: la comanda sale sola al enviar.
 * estilos: qué secciones van grandes o en negrita. igv: el porcentaje a desglosar (null = no se muestra).
 */
public record Formato(
        String documento,
        int anchoMm,
        String letra,
        int copias,
        String titulo,
        String mensaje,
        List<String> ocultos,
        boolean automatica,
        List<String> estilos,
        BigDecimal igv) {
}
