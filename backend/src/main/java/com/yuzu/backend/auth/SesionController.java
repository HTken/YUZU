package com.yuzu.backend.auth;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.config.CookieAuth;

import jakarta.servlet.http.HttpServletResponse;

/**
 * La sesión ya iniciada y el cambio de sucursal (Mejora 12). Están bajo /api/auth para que funcionen aunque la
 * sucursal actual esté suspendida (así el dueño puede pasar a otra).
 */
@RestController
@RequestMapping("/api/auth")
public class SesionController {

    private final SesionService sesiones;
    private final CookieAuth cookieAuth;

    public SesionController(SesionService sesiones, CookieAuth cookieAuth) {
        this.sesiones = sesiones;
        this.cookieAuth = cookieAuth;
    }

    /** La sesión de esta sucursal, si su cookie sigue vigente (una pestaña nueva no tiene que volver a entrar). */
    @GetMapping("/sesion")
    public SesionDto sesion(@AuthenticationPrincipal Jwt jwt) {
        return sesiones.actual(jwt);
    }

    @GetMapping("/sucursales")
    public List<SucursalDto> sucursales() {
        return sesiones.sucursales();
    }

    /** Deja lista la sesión de otra sucursal (su propia cookie); luego el navegador va a esa sucursal. */
    @PostMapping("/sucursales/{id}/entrar")
    public SesionDto entrar(@PathVariable Long id, HttpServletResponse response) {
        LoginResponse r = sesiones.entrar(id);
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookieAuth.sesionDeSucursal(r.subdominio(), r.token(), r.expiraEnSegundos()).toString());
        return r.sesion();
    }
}
