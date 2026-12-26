package com.yuzu.backend.impresion;

import java.util.List;

import com.yuzu.backend.negocio.NegocioDto;

/**
 * Lo que muestra Configuración > Comandas, precuenta y ticket. logo: la imagen como "data:...", o null. fabrica: cómo
 * viene cada documento, para "Volver a lo de fábrica".
 */
public record FormatosDto(List<Formato> formatos, String logo, NegocioDto negocio, List<Formato> fabrica) {
}
