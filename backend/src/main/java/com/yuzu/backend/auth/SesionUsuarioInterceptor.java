package com.yuzu.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import com.yuzu.backend.plataforma.AdministradorPlataformaRepository;
import com.yuzu.backend.usuario.Usuario;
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

    static final String MENSAJE_SOPORTE = "Tu sesión de soporte terminó. Vuelve a entrar desde la consola de YUZU.";

    private final UsuarioRepository usuarios;
    private final AdministradorPlataformaRepository administradores;

    public SesionUsuarioInterceptor(UsuarioRepository usuarios, AdministradorPlataformaRepository administradores) {
        this.usuarios = usuarios;
        this.administradores = administradores;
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
        Usuario usuario = usuarios.findByIdAndRestauranteId(Long.valueOf(jwt.getSubject()), restauranteDelUsuario)
                .filter(u -> (versionDelToken == null ? 0 : versionDelToken.intValue()) == u.getClaveVersion())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE));

        Number administradorDeSoporte = jwt.getClaim("soporte");
        if (usuario.isSoporte() || administradorDeSoporte != null) {
            revisarSoporte(request, jwt, usuario, administradorDeSoporte);
        }
        return true;
    }

    /** La sesión de soporte dura mientras siga válido el administrador de la consola que la abrió. */
    private void revisarSoporte(HttpServletRequest request, Jwt jwt, Usuario usuario, Number administradorId) {
        Number versionAdministrador = jwt.getClaim("soporteCv");
        boolean vigente = usuario.isSoporte() && administradorId != null && versionAdministrador != null
                && administradores.findById(administradorId.longValue())
                        .map(a -> a.isActivo() && a.getClaveVersion() == versionAdministrador.intValue())
                        .orElse(false);
        if (!vigente) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MENSAJE_SOPORTE);
        }
        // La cuenta de soporte no tiene contraseña, correo ni verificación en dos pasos propios.
        String ruta = request.getRequestURI();
        if (ruta.startsWith("/api/usuarios/2fa") || ruta.startsWith("/api/usuarios/mi-correo")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "En una sesión de soporte no hay correo ni verificación en dos pasos: son de la cuenta de cada persona.");
        }
    }
}
