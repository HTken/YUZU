package com.yuzu.backend.plataforma;

/**
 * Un administrador de un restaurante, visto desde la consola de YUZU: si tiene el 2FA, cuántos códigos de respaldo le
 * quedan, si está bloqueado por intentos fallidos, si ya se le quitó el 2FA antes (cuándo y quién) y si confirmó su correo
 * (sin correo confirmado no puede recuperar su contraseña solo).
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
        String dosFactoresQuitadoPor,
        boolean emailConfirmado) {
}
