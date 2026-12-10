package com.yuzu.backend.cliente;

import java.math.BigDecimal;

/**
 * Un cliente con lo básico de su consumo. cumpleanos va como 1990-05-21 (o null); ultimaVisita en formato
 * 2026-11-18T07:05:12Z (hora UTC) o null si todavía no tiene compras. Solo cuentan las ventas cobradas y no anuladas.
 */
public record ClienteDto(
        Long id,
        String dni,
        String nombre,
        String celular,
        String correo,
        String cumpleanos,
        String notas,
        int puntos,
        long visitas,
        BigDecimal gastado,
        String ultimaVisita) {
}
