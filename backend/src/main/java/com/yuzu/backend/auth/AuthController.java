package com.yuzu.backend.auth;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.config.CookieAuth;
import com.yuzu.backend.restaurante.ReglasSucursales;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;
    private final CookieAuth cookieAuth;

    public AuthController(AuthService authService, CookieAuth cookieAuth) {
        this.authService = authService;
        this.cookieAuth = cookieAuth;
    }

    @PostMapping("/auth/login")
    public LoginRespuestaDto login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        LoginResultado resultado = authService.login(request);
        if (resultado.requiere2fa()) {
            return LoginRespuestaDto.requiere2FA();
        }

        LoginResponse r = resultado.sesion();
        // Una cookie por sucursal: así el dueño puede tener dos sucursales abiertas en dos pestañas sin que se mezclen.
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookieAuth.sesionDeSucursal(r.subdominio(), r.token(), r.expiraEnSegundos()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookieAuth.cerrar(CookieAuth.COOKIE_RESTAURANTE).toString());
        return LoginRespuestaDto.de(r.sesion(), resultado.codigosRespaldoRestantes());
    }

    /** Cierra la sesión de la sucursal en la que está el navegador (las otras sucursales abiertas siguen). */
    @PostMapping("/auth/logout")
    public void logout(@RequestHeader(name = ReglasSucursales.ENCABEZADO, required = false) String sucursal,
                       HttpServletResponse response) {
        String cookie = ReglasSucursales.cookieDe(sucursal);
        if (cookie != null) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookieAuth.cerrar(cookie).toString());
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookieAuth.cerrar(CookieAuth.COOKIE_RESTAURANTE).toString());
    }

    @GetMapping("/me")
    public Map<String, String> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
                "usuario", jwt.getClaimAsString("usuario"),
                "rol", jwt.getClaimAsString("rol"),
                "restauranteId", jwt.getClaimAsString("restauranteId"));
    }
}
