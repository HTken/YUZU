package com.yuzu.backend.usuario;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.CodigosCorreoService;
import com.yuzu.backend.auth.EmisorSesion;
import com.yuzu.backend.auth.LoginResponse;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.suscripcion.SuscripcionService;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final SuscripcionService suscripcion;
    private final Sucursales sucursales;
    private final CodigosCorreoService cambiosDeClave;
    private final EmisorSesion emisor;
    private final RestauranteRepository restaurantes;

    public UsuarioService(UsuarioRepository usuarios,
                          PasswordEncoder passwordEncoder,
                          SuscripcionService suscripcion,
                          Sucursales sucursales,
                          CodigosCorreoService cambiosDeClave,
                          EmisorSesion emisor,
                          RestauranteRepository restaurantes) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.suscripcion = suscripcion;
        this.sucursales = sucursales;
        this.cambiosDeClave = cambiosDeClave;
        this.emisor = emisor;
        this.restaurantes = restaurantes;
    }

    /**
     * El usuario como quedó y, si quien lo cambió se cambió su propia contraseña, su sesión nueva (las de antes dejan
     * de servir al subir la versión de la contraseña, también la de esta pestaña si no se le da una nueva).
     */
    public record Actualizado(UsuarioDto usuario, LoginResponse sesionNueva) {
    }

    @Transactional(readOnly = true)
    public List<UsuarioDto> listar() {
        return usuarios.findByRestauranteIdAndSoporteFalseOrderByNombreAsc(SesionActual.restauranteId())
                .stream()
                .map(UsuarioDto::desde)
                .toList();
    }

    @Transactional
    public UsuarioDto crear(UsuarioCrearRequest request) {
        // El restaurante sale del token, nunca de lo que envía el navegador.
        Long restauranteId = SesionActual.restauranteId();
        String login = request.usuario().trim().toLowerCase();

        if (usuarios.existsByRestauranteIdAndUsuario(restauranteId, login)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese usuario ya existe en tu restaurante");
        }
        suscripcion.exigirCupoDeUsuario(restauranteId);

        Usuario usuario = new Usuario();
        usuario.setRestauranteId(restauranteId);
        usuario.setUsuario(login);
        usuario.setNombre(request.nombre().trim());
        usuario.setEmail(limpiar(request.email()));
        usuario.setRol(validarRol(request.rol()));
        usuario.setClaveHash(passwordEncoder.encode(request.clave()));
        return UsuarioDto.desde(usuarios.save(usuario));
    }

    @Transactional
    public Actualizado actualizar(Long id, UsuarioActualizarRequest request) {
        Long restauranteId = SesionActual.restauranteId();

        // Si el usuario es de otro restaurante, se responde "no encontrado".
        Usuario usuario = usuarios.findByIdAndRestauranteId(id, restauranteId)
                .filter(u -> !u.isSoporte())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        String rol = validarRol(request.rol());
        boolean activo = request.activo();

        boolean esElMismo = usuario.getId().equals(SesionActual.usuarioId());
        if (esElMismo && (!activo || !Rol.ADMIN.name().equals(rol))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No puedes desactivarte ni quitarte el rol de administrador");
        }

        // Volver a activar a alguien también consume un cupo del plan.
        if (activo && !usuario.isActivo()) {
            suscripcion.exigirCupoDeUsuario(restauranteId);
        }

        // Entrar a todas las sucursales (Mejora 12): lo da o lo quita solo quien ya entra a todas, nunca a sí mismo.
        Boolean todas = request.todasLasSucursales();
        if (todas != null && todas != usuario.isTodasLasSucursales()) {
            exigirDueno();
            if (esElMismo) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puedes cambiar tu propio permiso de entrar a todas las sucursales. Pídeselo a otro dueño.");
            }
            if (todas && !Rol.ADMIN.name().equals(rol)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Solo un administrador puede entrar a todas las sucursales.");
            }
            usuario.setTodasLasSucursales(todas);
        }
        if (!Rol.ADMIN.name().equals(rol)) {
            usuario.setTodasLasSucursales(false);
        }

        // Un correo distinto queda sin confirmar: esa persona lo confirma con el código en Configuración > Seguridad.
        String correo = limpiar(request.email());
        if (correo == null || !correo.equalsIgnoreCase(usuario.getEmail() == null ? "" : usuario.getEmail())) {
            usuario.setEmailConfirmadoEn(null);
        }
        usuario.setNombre(request.nombre().trim());
        usuario.setEmail(correo);
        usuario.setRol(rol);
        usuario.setActivo(activo);

        // Contraseña nueva: se cierran sus sesiones abiertas en otros equipos y, si tiene correo confirmado, se le avisa.
        boolean cambioClave = request.clave() != null && !request.clave().isBlank();
        if (cambioClave) {
            cambiosDeClave.cambiarClave(usuario, request.clave(), false);
        }
        Usuario guardado = usuarios.save(usuario);

        LoginResponse sesionNueva = null;
        if (cambioClave && esElMismo) {
            Restaurante restaurante = restaurantes.findById(restauranteId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
            sesionNueva = emisor.emitir(guardado, restaurante, sucursales.accesibles(guardado).size());
        }
        return new Actualizado(UsuarioDto.desde(guardado), sesionNueva);
    }

    /** Que quien hace el cambio entre a más de una sucursal (es el dueño del grupo). */
    private void exigirDueno() {
        boolean dueno = usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> sucursales.accesibles(u).size() > 1)
                .orElse(false);
        if (!dueno) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Solo el dueño (quien entra a todas las sucursales) puede cambiar este permiso.");
        }
    }

    private static String validarRol(String rol) {
        try {
            return Rol.valueOf(rol.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El rol no es válido");
        }
    }

    private static String limpiar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        return texto.trim();
    }
}
