package com.yuzu.backend.impresion;

import java.util.List;

import com.yuzu.backend.negocio.NegocioDto;

/** Lo que muestra Configuración > Comandas, precuenta y ticket. logo: la imagen como "data:...", o null. */
public record FormatosDto(List<Formato> formatos, String logo, NegocioDto negocio) {
}
