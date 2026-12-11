package com.yuzu.backend.plataforma;

/**
 * Un administrador de un restaurante, visto desde la consola de YUZU: si tiene el 2FA, cuántos códigos de respaldo le
 * quedan, si está bloqueado por intentos fallidos y si ya se le quitó el 2FA antes (cuándo y quién).
 */
public record AdministradorRestauranteDto(
        Long id,
        String usuario,
        String nombre,
        String email,
        boolean activo,
        boolean dosFactores,
        int codigosRestantes,
        String bloqueadoHasta,
        String dosFactoresQuitadoEn,
        String dosFactoresQuitadoPor) {
}
