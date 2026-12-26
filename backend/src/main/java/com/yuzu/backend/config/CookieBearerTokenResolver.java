package com.yuzu.backend.config;

import java.util.Set;

import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

import com.yuzu.backend.restaurante.ReglasSucursales;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * El navegador manda el token en una cookie httpOnly (así nunca queda accesible desde JavaScript). Si no
 * hay cookie, se acepta igual el encabezado Authorization, que es lo que usan las pruebas automatizadas y
 * cualquier llamada directa a la API (Postman, etc).
 * <p>
 * Cada sucursal tiene su propia cookie ({@code yuzu_token_<subdominio>}, Mejora 12): la pantalla dice en qué sucursal
 * está con el encabezado {@code X-Yuzu-Sucursal} (o, en la conexión en vivo, que no admite encabezados, con
 * {@code ?sucursal=}). Así el dueño puede tener dos sucursales abiertas en dos pestañas sin que una use la sesión de la
 * otra. Sin ese dato se usa la cookie de antes ({@code yuzu_token}).
 * <p>
 * En login/logout se ignora cualquier cookie existente: a diferencia del encabezado (que controlaba el
 * frontend y nunca mandaba en el login), el navegador adjunta la cookie sola aunque esté vencida; si se
 * intentara validar ahí, fallaría la autenticación antes de llegar al controlador y bloquearía el propio
 * login que se supone la debe reemplazar.
 */
public class CookieBearerTokenResolver implements BearerTokenResolver {

    private static final Set<String> SIN_COOKIE = Set.of(
            "/api/auth/login", "/api/auth/logout", "/api/auth/soporte",
            "/api/plataforma/auth/login", "/api/plataforma/auth/logout");

    private final DefaultBearerTokenResolver resolverDeEncabezado = new DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request) {
        // "Olvidé mi contraseña" tampoco usa sesión: una cookie vencida no debe impedir recuperarla.
        if (SIN_COOKIE.contains(request.getRequestURI())
                || request.getRequestURI().startsWith("/api/auth/recuperar/")) {
            return null;
        }

        String nombreCookie = request.getRequestURI().contains("/api/plataforma")
                ? CookieAuth.COOKIE_PLATAFORMA
                : cookieDelRestaurante(request);

        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (nombreCookie.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        return resolverDeEncabezado.resolve(request);
    }

    private static String cookieDelRestaurante(HttpServletRequest request) {
        String sucursal = request.getHeader(ReglasSucursales.ENCABEZADO);
        if (sucursal == null && "GET".equals(request.getMethod())) {
            sucursal = request.getParameter(ReglasSucursales.PARAMETRO);
        }
        String cookie = ReglasSucursales.cookieDe(sucursal);
        return cookie != null ? cookie : CookieAuth.COOKIE_RESTAURANTE;
    }
}
