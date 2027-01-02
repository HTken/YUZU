package com.yuzu.backend.pedido;

import java.math.BigDecimal;

/**
 * Los datos de un pedido para llevar o delivery. etapa: EN_PREPARACION, LISTO, EN_CAMINO o ENTREGADO. Las fechas en
 * formato 2026-11-18T07:05:12Z (hora UTC), o null si todavía no pasó.
 */
public record EntregaDto(
        Integer numeroOrden,
        String etapa,
        String contactoNombre,
        String contactoTelefono,
        String direccion,
        String referencia,
        BigDecimal costoEnvio,
        BigDecimal pagaCon,
        String repartidor,
        String nota,
        String listoEn,
        String enCaminoEn,
        String entregadoEn,
        String ubicacion) {
}
