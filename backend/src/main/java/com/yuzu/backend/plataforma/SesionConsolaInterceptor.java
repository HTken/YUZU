package com.yuzu.backend.plataforma;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * En cada petición con una sesión de la consola, revisa que la contraseña no haya cambiado desde que se abrió: si el
 * SUPERADMIN la cambió en Mi cuenta, sus otras sesiones dejan de servir de inmediato (sin esperar a que venza el
 * token). Las sesiones de los restaurantes no se tocan.
 */
@Component
public class SesionConsolaInterceptor implements HandlerInterceptor {

    static final String MENSAJE = "Tu contraseña de la consola cambió en otra sesión. Vuelve a entrar con la nueva.";

    private final AdministradorPlataformaRepository administradores;

    public SesionConsolaInterceptor(AdministradorPlataformaRepository administradores) {
        this.administradores = administradores;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return true;
        }
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !(autenticacion.getPrincipal() instanceof Jwt jwt)
                || !"PLATAFORMA".equals(jwt.getClaimAsString("tipo"))) {
            return true;
        }
        Number versionDelToken = jwt.getClaim("cv");
        boolean vigente = administradores.findById(Long.valueOf(jwt.getSubject()))
                .map(admin -> ReglasClaveSuperadmin.sesionVigente(versionDelToken, admin.getClaveVersion()))
                .orElse(false);
        if (!vigente) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE);
        }
        return true;
    }
}
