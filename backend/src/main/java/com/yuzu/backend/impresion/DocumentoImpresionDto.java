package com.yuzu.backend.impresion;

import com.yuzu.backend.negocio.NegocioDto;

/**
 * Todo lo necesario para imprimir: el contenido guardado y el formato de ahora. areaId 0 es la Cocina (null en una
 * precuenta). Solo viene uno de comanda o precuenta, según el tipo.
 */
public record DocumentoImpresionDto(
        Long id,
        String tipo,
        Long areaId,
        boolean copia,
        String creadoEn,
        Formato formato,
        NegocioDto negocio,
        String logo,
        ComandaContenido comanda,
        PrecuentaContenido precuenta) {
}
