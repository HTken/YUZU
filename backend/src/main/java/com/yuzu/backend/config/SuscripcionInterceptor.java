package com.yuzu.backend.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.yuzu.backend.suscripcion.SuscripcionService;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Si la suscripción del restaurante está suspendida, bloquea el resto de la API. */
@Component
public class SuscripcionInterceptor implements HandlerInterceptor {

    private final SuscripcionService suscripcion;

    public SuscripcionInterceptor(SuscripcionService suscripcion) {
        this.suscripcion = suscripcion;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Solo al llegar la petición. Cuando se cierra una conexión en vivo (/api/eventos), Spring vuelve a pasar por
        // aquí para terminarla: no hay nada que revisar, y fallar ahí ya no le podría avisar a nadie.
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return true;
        }
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof Jwt) {
            suscripcion.exigirActiva(SesionActual.restauranteId());
        }
        return true;
    }
}
