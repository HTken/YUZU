package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.util.List;

/**
 * Los insumos del periodo: solo aparecen los que tuvieron consumo, merma, entradas o faltante. sucursales: en el
 * informe de todas las sucursales (Mejora 12), cuáles se sumaron; vacío en el de una sola.
 */
public record InformeInsumosDto(
        String desde,
        String hasta,
        BigDecimal compras,
        int insumosConFaltante,
        List<InsumoPeriodoDto> insumos,
        List<String> sucursales) {
}
