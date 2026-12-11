package com.yuzu.backend.auth;

/**
 * Lo que recibe el navegador al hacer login: o falta el código de 2FA, o ya quedó la sesión iniciada. Si entró con un
 * código de respaldo, {@code codigosRespaldoRestantes} dice cuántos le quedan (para avisarle); si no, viene vacío.
 */
public record LoginRespuestaDto(boolean requiere2fa, SesionDto sesion, Integer codigosRespaldoRestantes) {

    public static LoginRespuestaDto requiere2FA() {
        return new LoginRespuestaDto(true, null, null);
    }

    public static LoginRespuestaDto de(SesionDto sesion, Integer codigosRespaldoRestantes) {
        return new LoginRespuestaDto(false, sesion, codigosRespaldoRestantes);
    }
}
