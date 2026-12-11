package com.yuzu.backend.plataforma;

/**
 * Lo que recibe el navegador al hacer login: o falta el código de 2FA, o ya quedó la sesión iniciada. Si entró con un
 * código de respaldo, {@code codigosRespaldoRestantes} dice cuántos le quedan; si no, viene vacío.
 */
public record PlataformaLoginRespuestaDto(boolean requiere2fa, PlataformaSesionDto sesion,
                                          Integer codigosRespaldoRestantes) {

    public static PlataformaLoginRespuestaDto requiere2FA() {
        return new PlataformaLoginRespuestaDto(true, null, null);
    }

    public static PlataformaLoginRespuestaDto de(PlataformaSesionDto sesion, Integer codigosRespaldoRestantes) {
        return new PlataformaLoginRespuestaDto(false, sesion, codigosRespaldoRestantes);
    }
}
