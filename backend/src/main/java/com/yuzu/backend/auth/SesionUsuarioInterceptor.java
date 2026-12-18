package com.yuzu.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * En cada petición con la sesión de alguien de un restaurante, revisa que su contraseña no haya cambiado desde que
 * entró (recuperación por correo o cambio en Configuración > Usuarios): si cambió, esa sesión deja de servir en ese
 * momento. Los tokens de antes de V31 no traen la versión y cuentan como 0. La consola tiene su propio control
 * (SesionConsolaInterceptor).
 */
@Component
public class SesionUsuarioInterceptor implements HandlerInterceptor {

    static final String MENSAJE = "Tu contraseña cambió. Vuelve a entrar con la nueva.";

    private final UsuarioRepository usuarios;

    public SesionUsuarioInterceptor(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return true;
        }
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !(autenticacion.getPrincipal() instanceof Jwt jwt)) {
            return true;
        }
        Number restauranteId = jwt.getClaim("restauranteId");
        if (restauranteId == null) {
            return true; // la consola de YUZU
        }
        Number deDondeEs = jwt.getClaim("usuarioRestauranteId");
        long restauranteDelUsuario = (deDondeEs != null ? deDondeEs : restauranteId).longValue();
        Number versionDelToken = jwt.getClaim("cv");
        boolean vigente = usuarios.findByIdAndRestauranteId(Long.valueOf(jwt.getSubject()), restauranteDelUsuario)
                .map(u -> (versionDelToken == null ? 0 : versionDelToken.intValue()) == u.getClaveVersion())
                .orElse(false);
        if (!vigente) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE);
        }
        return true;
    }
}
