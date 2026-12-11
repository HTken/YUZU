package com.yuzu.backend.plataforma;

/**
 * Lo que devuelve {@code PlataformaAuthService.login}: o falta el código de 2FA ({@code sesion} viene vacío), o el
 * login ya quedó completo y {@code sesion} trae el token para la cookie. Si entró con un código de respaldo,
 * {@code codigosRespaldoRestantes} dice cuántos le quedan; si no, viene vacío.
 */
public record PlataformaLoginResultado(boolean requiere2fa, PlataformaLoginResponse sesion,
                                       Integer codigosRespaldoRestantes) {

    public static PlataformaLoginResultado requiere2FA() {
        return new PlataformaLoginResultado(true, null, null);
    }

    public static PlataformaLoginResultado completo(PlataformaLoginResponse sesion, Integer codigosRespaldoRestantes) {
        return new PlataformaLoginResultado(false, sesion, codigosRespaldoRestantes);
    }
}
