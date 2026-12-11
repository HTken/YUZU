package com.yuzu.backend.config;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cuando el dueño entró con su cuenta a otra de sus sucursales (Mejora 12), revisa en cada petición que todavía pueda:
 * si le quitaron la marca "todas las sucursales", lo desactivaron o la sucursal dejó el grupo, su sesión ahí deja de
 * servir de inmediato (sin esperar a que venza el token). Las sesiones en el propio restaurante no se tocan.
 */
@Component
public class AccesoSucursalInterceptor implements HandlerInterceptor {

    private final UsuarioRepository usuarios;
    private final RestauranteRepository restaurantes;
    private final Sucursales sucursales;

    public AccesoSucursalInterceptor(UsuarioRepository usuarios, RestauranteRepository restaurantes,
                                     Sucursales sucursales) {
        this.usuarios = usuarios;
        this.restaurantes = restaurantes;
        this.sucursales = sucursales;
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
        Number deDondeEs = jwt.getClaim("usuarioRestauranteId");
        Number dondeEsta = jwt.getClaim("restauranteId");
        if (deDondeEs == null || dondeEsta == null) {
            return true;
        }
        boolean puede = usuarios.findByIdAndRestauranteId(Long.valueOf(jwt.getSubject()), deDondeEs.longValue())
                .flatMap(u -> restaurantes.findById(dondeEsta.longValue()).map(r -> sucursales.puedeEntrar(u, r)))
                .orElse(false);
        if (!puede) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Ya no tienes acceso a esta sucursal. Vuelve a iniciar sesión.");
        }
        return true;
    }
}
