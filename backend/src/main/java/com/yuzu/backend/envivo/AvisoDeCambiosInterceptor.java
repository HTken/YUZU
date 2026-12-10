package com.yuzu.backend.envivo;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Después de cada cambio que salió bien (un POST, PUT o DELETE con respuesta correcta), avisa a las pantallas en vivo
 * del restaurante qué cambió. Corre cuando la petición ya terminó: para entonces el cambio ya quedó guardado en la base
 * de datos, así que cuando una pantalla vuelva a pedir sus datos, ya los ve.
 */
@Component
public class AvisoDeCambiosInterceptor implements HandlerInterceptor {

    private final CanalEnVivo canal;

    public AvisoDeCambiosInterceptor(CanalEnVivo canal) {
        this.canal = canal;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception error) {
        if (error != null || request.getDispatcherType() != DispatcherType.REQUEST) {
            return;
        }
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        List<String> temas = ReglasEnVivo.temas(request.getMethod(), ruta, response.getStatus());
        if (temas.isEmpty()) {
            return;
        }
        Long restauranteId = restauranteDeLaSesion();
        if (restauranteId != null) {
            canal.publicar(restauranteId, temas);
        }
    }

    /** El restaurante del token, o null si la petición no es de un restaurante (por ejemplo, la consola de plataforma). */
    private static Long restauranteDeLaSesion() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof Jwt jwt
                && jwt.getClaim("restauranteId") instanceof Number id) {
            return id.longValue();
        }
        return null;
    }
}
