package com.yuzu.backend.auth;

/**
 * Cómo está el 2FA de la propia cuenta: si está activado, cuántos códigos de respaldo le quedan sin usar y, si se lo
 * quitaron desde la consola de YUZU (porque perdió el celular), cuándo y quién (solo administradores de restaurante).
 */
public record TotpEstadoDto(boolean activo, int codigosRestantes, String quitadoEn, String quitadoPor) {

    public static TotpEstadoDto de(boolean activo, int codigosRestantes) {
        return new TotpEstadoDto(activo, codigosRestantes, null, null);
    }
}
