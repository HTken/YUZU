package com.yuzu.backend.impresion;

import java.util.List;

/**
 * Lo que lleva una comanda. etiqueta: "Mesa 1" o "Delivery N.° 4"; contacto: a nombre de quién (para llevar y
 * delivery); hora en UTC (2026-11-18T07:05:12Z).
 */
public record ComandaContenido(
        Integer numero,
        String area,
        String etiqueta,
        String salon,
        String mozo,
        String contacto,
        String hora,
        List<LineaComanda> items,
        /** MESA, PARA_LLEVAR o DELIVERY; los datos de entrega y la observación son de los pedidos sin mesa. */
        String tipo,
        String telefono,
        String direccion,
        String referencia,
        String observacion) {
}
