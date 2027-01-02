package com.yuzu.backend.plataforma;

import java.math.BigDecimal;

/**
 * Un restaurante en la consola. {@code sucursalDe}/{@code sucursalDeNombre}: la principal, si es una sucursal (Mejora
 * 12); {@code sucursales}: cuántas sucursales tiene, si es una principal.
 */
public record RestauranteResumenDto(
        Long id,
        String nombre,
        String subdominio,
        String estado,
        Long planId,
        String plan,
        String venceEn,
        int diasRestantes,
        int usuariosActivos,
        int maxUsuarios,
        Long sucursalDe,
        String sucursalDeNombre,
        int sucursales,
        /** De "Datos del negocio" (lo pone el restaurante, o la consola al crearlo). Pueden venir vacíos. */
        String ruc,
        String razonSocial,
        /** El precio al mes de su plan. */
        BigDecimal precioMensual,
        /** El WhatsApp del dueño ("51987654321"), o null. */
        String whatsapp) {
}
