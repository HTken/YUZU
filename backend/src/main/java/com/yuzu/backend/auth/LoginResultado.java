package com.yuzu.backend.auth;

/**
 * Lo que devuelve {@code AuthService.login}: o falta el código de 2FA ({@code sesion} viene vacío), o el login ya quedó
 * completo y {@code sesion} trae el token para la cookie. Si entró con un código de respaldo (perdió el celular),
 * {@code codigosRespaldoRestantes} dice cuántos le quedan; si no, viene vacío.
 */
public record LoginResultado(boolean requiere2fa, LoginResponse sesion, Integer codigosRespaldoRestantes) {

    public static LoginResultado requiere2FA() {
        return new LoginResultado(true, null, null);
    }

    public static LoginResultado completo(LoginResponse sesion, Integer codigosRespaldoRestantes) {
        return new LoginResultado(false, sesion, codigosRespaldoRestantes);
    }
}
