package com.yuzu.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * La sesión ya iniciada: recuperarla en otra pestaña o subdominio, ver las sucursales a las que se puede entrar y
 * cambiar de sucursal sin volver a escribir la clave (Mejora 12).
 */
@Service
public class SesionService {

    private final UsuarioRepository usuarios;
    private final RestauranteRepository restaurantes;
    private final PlanRepository planes;
    private final Sucursales sucursales;
    private final EmisorSesion emisor;

    public SesionService(UsuarioRepository usuarios, RestauranteRepository restaurantes, PlanRepository planes,
                         Sucursales sucursales, EmisorSesion emisor) {
        this.usuarios = usuarios;
        this.restaurantes = restaurantes;
        this.planes = planes;
        this.sucursales = sucursales;
        this.emisor = emisor;
    }

    /** La sesión de esta cookie (para que una pestaña nueva de la sucursal no tenga que iniciar sesión otra vez). */
    @Transactional(readOnly = true)
    public SesionDto actual(Jwt jwt) {
        Usuario usuario = usuarioDeLaSesion();
        Restaurante restaurante = restaurante(SesionActual.restauranteId());
        long segundos = jwt.getExpiresAt() == null ? 0
                : Math.max(0, Duration.between(Instant.now(), jwt.getExpiresAt()).getSeconds());
        return new SesionDto(segundos, usuario.getUsuario(), usuario.getNombre(), usuario.getRol(),
                restaurante.getNombre(), restaurante.getSubdominio(), sucursales.accesibles(usuario).size(),
                SesionActual.esSoporte());
    }

    /** Las sucursales a las que puede entrar quien inició sesión (solo la suya si no es el dueño de un grupo). */
    @Transactional(readOnly = true)
    public List<SucursalDto> sucursales() {
        Usuario usuario = usuarioDeLaSesion();
        Long actual = SesionActual.restauranteId();
        Map<Long, Plan> planesPorId = planes.findAll().stream()
                .collect(Collectors.toMap(Plan::getId, Function.identity()));
        return sucursales.accesibles(usuario).stream()
                .map(r -> new SucursalDto(r.getId(), r.getNombre(), r.getSubdominio(), r.getEstado(),
                        planesPorId.containsKey(r.getPlanId()) ? planesPorId.get(r.getPlanId()).getNombre() : "",
                        r.getVenceEn().toString(), r.getId().equals(actual), r.getSucursalDe() == null))
                .toList();
    }

    /** Una sesión nueva en otra sucursal del grupo. Si no puede entrar ahí, responde "no encontrada". */
    @Transactional(readOnly = true)
    public LoginResponse entrar(Long restauranteId) {
        Usuario usuario = usuarioDeLaSesion();
        Restaurante destino = restaurantes.findById(restauranteId)
                .filter(r -> sucursales.puedeEntrar(usuario, r))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sucursal no encontrada"));
        return emisor.emitir(usuario, destino, sucursales.accesibles(usuario).size());
    }

    private Usuario usuarioDeLaSesion() {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .filter(Usuario::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Tu sesión ya no es válida. Vuelve a iniciar sesión."));
    }

    private Restaurante restaurante(Long id) {
        return restaurantes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
    }
}
