package com.yuzu.backend.auth;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.ReglasCodigosCorreo.Estado;
import com.yuzu.backend.auth.ReglasCodigosCorreo.Proposito;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Los códigos que llegan por correo:
 * <ul>
 * <li><b>Recuperar la contraseña</b> ("Olvidé mi contraseña", sin sesión): se pide con el usuario y llega un código al
 * correo <b>confirmado</b> de esa persona; con el código se elige la contraseña nueva. La respuesta al pedirlo es
 * siempre la misma, exista o no el usuario (así nadie averigua qué usuarios hay).</li>
 * <li><b>Confirmar el correo</b> (Configuración > Seguridad, con sesión): el correo nuevo no se guarda en la cuenta
 * hasta que se escribe el código que llegó a ese correo.</li>
 * </ul>
 * Cambiar la contraseña sube su versión: las sesiones abiertas en otros equipos dejan de servir (SesionUsuarioInterceptor).
 */
@Service
public class CodigosCorreoService {

    private static final Logger log = LoggerFactory.getLogger(CodigosCorreoService.class);

    static final String MENSAJE_PEDIDO = "Si ese usuario existe y tiene un correo confirmado, le mandamos un código de "
            + "6 números. Puede tardar un par de minutos; revisa también la carpeta de spam.";
    static final String MENSAJE_CODIGO_MALO = "El código no es correcto o ya no sirve (vence a los "
            + ReglasCodigosCorreo.MINUTOS_VALIDEZ + " minutos y aguanta " + ReglasCodigosCorreo.MAX_INTENTOS
            + " intentos). Revisa el último correo que te llegó o pide un código nuevo.";

    private final CodigoCorreoRepository codigos;
    private final UsuarioRepository usuarios;
    private final RestauranteRepository restaurantes;
    private final Sucursales sucursales;
    private final PasswordEncoder passwordEncoder;
    private final CorreoSaliente correo;
    private final String secreto;
    private final SecureRandom azar = new SecureRandom();

    public CodigosCorreoService(CodigoCorreoRepository codigos, UsuarioRepository usuarios,
                                RestauranteRepository restaurantes, Sucursales sucursales,
                                PasswordEncoder passwordEncoder, CorreoSaliente correo,
                                @Value("${yuzu.jwt.secret}") String secreto) {
        this.codigos = codigos;
        this.usuarios = usuarios;
        this.restaurantes = restaurantes;
        this.sucursales = sucursales;
        this.passwordEncoder = passwordEncoder;
        this.correo = correo;
        this.secreto = secreto;
    }

    // ---------- Recuperar la contraseña (sin sesión) ----------

    /** Manda el código si corresponde. Devuelve siempre el mismo mensaje. */
    @Transactional
    public String pedirRecuperacion(String subdominio, String nombreUsuario) {
        Optional<Usuario> encontrado = buscar(subdominio, nombreUsuario);
        if (encontrado.isEmpty()) {
            log.info("Recuperar contraseña: no hay un usuario activo «{}» en «{}» (no se manda nada)",
                    nombreUsuario, subdominio);
            return MENSAJE_PEDIDO;
        }
        Usuario usuario = encontrado.get();
        if (usuario.getEmail() == null || usuario.getEmailConfirmadoEn() == null) {
            log.info("Recuperar contraseña: «{}» (restaurante {}) no tiene un correo confirmado (no se manda nada)",
                    usuario.getUsuario(), usuario.getRestauranteId());
            return MENSAJE_PEDIDO;
        }
        LocalDateTime ahora = Tiempo.ahora();
        if (!ReglasCodigosCorreo.puedeMandarOtro(codigos.countByUsuarioIdAndPropositoAndCreadoEnAfter(
                usuario.getId(), Proposito.RECUPERAR_CLAVE, ahora.minusHours(1)))) {
            log.info("Recuperar contraseña: «{}» ya pidió {} códigos en la última hora (no se manda otro)",
                    usuario.getUsuario(), ReglasCodigosCorreo.MAX_POR_HORA);
            return MENSAJE_PEDIDO;
        }
        String codigo = nuevoCodigo(usuario, Proposito.RECUPERAR_CLAVE, usuario.getEmail(), ahora);
        boolean enviado = correo.enviar(usuario.getEmail(), ReglasCodigosCorreo.recuperarClave(
                nombreRestaurante(usuario), usuario.getNombre(), usuario.getUsuario(), codigo));
        log.info("Recuperar contraseña: código para «{}» (restaurante {}) {} a {}", usuario.getUsuario(),
                usuario.getRestauranteId(), enviado ? "mandado" : "NO se pudo mandar",
                ReglasCodigosCorreo.enmascarar(usuario.getEmail()));
        return MENSAJE_PEDIDO;
    }

    /**
     * Cambia la contraseña con el código que llegó al correo. Un código equivocado cuenta como intento (por eso no se
     * deshace lo guardado al responder con error).
     */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void recuperar(String subdominio, String nombreUsuario, String codigoEscrito, String claveNueva) {
        Usuario usuario = buscar(subdominio, nombreUsuario).orElseThrow(CodigosCorreoService::codigoMalo);
        CodigoCorreo codigo = verificar(usuario, Proposito.RECUPERAR_CLAVE, codigoEscrito);

        String problema = ReglasCodigosCorreo.problemaClave(usuario.getUsuario(), claveNueva);
        if (problema != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, problema);
        }
        LocalDateTime ahora = Tiempo.ahora();
        codigo.setUsadoEn(ahora);
        codigos.save(codigo);
        codigos.anularPendientes(usuario.getId(), Proposito.RECUPERAR_CLAVE, ahora);

        cambiarClave(usuario, claveNueva, true);
        // Demostró que el correo es suyo: si estaba bloqueado por intentos fallidos, ya puede entrar.
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        usuarios.save(usuario);
        log.info("Recuperar contraseña: «{}» (restaurante {}) eligió una contraseña nueva con el código del correo",
                usuario.getUsuario(), usuario.getRestauranteId());
    }

    /**
     * Pone la contraseña nueva, sube la versión (cierra las sesiones de otros equipos) y avisa por correo si la persona
     * tiene un correo confirmado. Lo usan la recuperación y Configuración > Usuarios. No guarda: guarda quien llama.
     */
    public void cambiarClave(Usuario usuario, String claveNueva, boolean porRecuperacion) {
        LocalDateTime ahora = Tiempo.ahora();
        usuario.setClaveHash(passwordEncoder.encode(claveNueva));
        usuario.setClaveVersion(usuario.getClaveVersion() + 1);
        usuario.setClaveCambiadaEn(ahora);
        if (usuario.getEmail() != null && usuario.getEmailConfirmadoEn() != null) {
            correo.enviar(usuario.getEmail(), ReglasCodigosCorreo.claveCambiada(nombreRestaurante(usuario),
                    usuario.getNombre(), usuario.getUsuario(), ahora, porRecuperacion));
        }
    }

    // ---------- Confirmar el correo (con sesión) ----------

    @Transactional(readOnly = true)
    public MiCorreoDto miCorreo() {
        return estado(actual());
    }

    @Transactional
    public MiCorreoDto pedirConfirmacion(String correoEscrito) {
        Usuario usuario = actual();
        String nuevo = ReglasCodigosCorreo.normalizarCorreo(correoEscrito);
        if (nuevo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Escribe un correo válido, por ejemplo: nombre@gmail.com");
        }
        if (nuevo.equalsIgnoreCase(usuario.getEmail() == null ? "" : usuario.getEmail())
                && usuario.getEmailConfirmadoEn() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese correo ya está confirmado.");
        }
        if (!correo.configurado()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "YUZU todavía no puede mandar correos "
                    + "(falta configurar el correo del servidor). Avísale al soporte de YUZU.");
        }
        LocalDateTime ahora = Tiempo.ahora();
        if (!ReglasCodigosCorreo.puedeMandarOtro(codigos.countByUsuarioIdAndPropositoAndCreadoEnAfter(
                usuario.getId(), Proposito.CONFIRMAR_CORREO, ahora.minusHours(1)))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Ya te mandamos "
                    + ReglasCodigosCorreo.MAX_POR_HORA + " códigos en la última hora. Revisa tu carpeta de spam o "
                    + "espera un rato antes de pedir otro.");
        }
        String codigo = nuevoCodigo(usuario, Proposito.CONFIRMAR_CORREO, nuevo, ahora);
        boolean enviado = correo.enviar(nuevo, ReglasCodigosCorreo.confirmarCorreo(nombreRestaurante(usuario),
                usuario.getNombre(), usuario.getUsuario(), codigo));
        if (!enviado) {
            codigos.anularPendientes(usuario.getId(), Proposito.CONFIRMAR_CORREO, ahora);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No se pudo mandar el correo a " + nuevo
                    + ". Revisa que esté bien escrito o inténtalo en unos minutos.");
        }
        log.info("Confirmar correo: código para «{}» (restaurante {}) mandado a {}", usuario.getUsuario(),
                usuario.getRestauranteId(), ReglasCodigosCorreo.enmascarar(nuevo));
        return estado(usuario);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public MiCorreoDto confirmar(String codigoEscrito) {
        Usuario usuario = actual();
        CodigoCorreo codigo = verificar(usuario, Proposito.CONFIRMAR_CORREO, codigoEscrito);
        LocalDateTime ahora = Tiempo.ahora();
        codigo.setUsadoEn(ahora);
        codigos.save(codigo);
        usuario.setEmail(codigo.getCorreo());
        usuario.setEmailConfirmadoEn(ahora);
        usuarios.save(usuario);
        log.info("Confirmar correo: «{}» (restaurante {}) confirmó {}", usuario.getUsuario(),
                usuario.getRestauranteId(), ReglasCodigosCorreo.enmascarar(codigo.getCorreo()));
        return estado(usuario);
    }

    // ---------- Lo común ----------

    private String nuevoCodigo(Usuario usuario, Proposito proposito, String destino, LocalDateTime ahora) {
        codigos.borrarViejos(ahora.minusDays(7));
        codigos.anularPendientes(usuario.getId(), proposito, ahora);
        String codigo = ReglasCodigosCorreo.generar(azar);
        CodigoCorreo fila = new CodigoCorreo();
        fila.setUsuarioId(usuario.getId());
        fila.setProposito(proposito);
        fila.setCorreo(destino);
        fila.setHuella(ReglasCodigosCorreo.huella(secreto, usuario.getId(), proposito, codigo));
        fila.setCreadoEn(ahora);
        fila.setVenceEn(ahora.plusMinutes(ReglasCodigosCorreo.MINUTOS_VALIDEZ));
        codigos.save(fila);
        return codigo;
    }

    /** El último código que se mandó para eso, si es el que escribió y todavía sirve. Si no, cuenta el intento. */
    private CodigoCorreo verificar(Usuario usuario, Proposito proposito, String codigoEscrito) {
        CodigoCorreo codigo = codigos.findFirstByUsuarioIdAndPropositoOrderByIdDesc(usuario.getId(), proposito)
                .orElseThrow(CodigosCorreoService::codigoMalo);
        LocalDateTime ahora = Tiempo.ahora();
        if (ReglasCodigosCorreo.estado(codigo.getVenceEn(), codigo.getUsadoEn(), codigo.getIntentos(), ahora)
                != Estado.VIGENTE) {
            throw codigoMalo();
        }
        String normalizado = ReglasCodigosCorreo.normalizar(codigoEscrito);
        if (normalizado == null || !ReglasCodigosCorreo.coinciden(codigo.getHuella(),
                ReglasCodigosCorreo.huella(secreto, usuario.getId(), proposito, normalizado))) {
            codigo.setIntentos(codigo.getIntentos() + 1);
            codigos.save(codigo);
            throw codigoMalo();
        }
        return codigo;
    }

    /**
     * El usuario activo de ese restaurante o, si no lo hay, el dueño del grupo que entra con su misma cuenta a todas las
     * sucursales (igual que en el login), solo si hay uno.
     */
    private Optional<Usuario> buscar(String subdominio, String nombreUsuario) {
        if (subdominio == null || nombreUsuario == null || nombreUsuario.isBlank()) {
            return Optional.empty();
        }
        Optional<Restaurante> restaurante = restaurantes.findBySubdominio(subdominio.trim().toLowerCase());
        if (restaurante.isEmpty()) {
            return Optional.empty();
        }
        String nombre = nombreUsuario.trim().toLowerCase();
        Optional<Usuario> propio = usuarios.findByRestauranteIdAndUsuario(restaurante.get().getId(), nombre)
                .filter(u -> u.isActivo() && !u.isSoporte());
        if (propio.isPresent()) {
            return propio;
        }
        List<Long> grupo = sucursales.idsDelGrupo(restaurante.get().getId());
        if (grupo.size() < 2) {
            return Optional.empty();
        }
        List<Usuario> duenos = usuarios.findByRestauranteIdInAndUsuarioAndRolAndActivoTrueAndTodasLasSucursalesTrue(
                grupo, nombre, "ADMIN");
        return duenos.size() == 1 ? Optional.of(duenos.get(0)) : Optional.empty();
    }

    private Usuario actual() {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    private MiCorreoDto estado(Usuario usuario) {
        LocalDateTime ahora = Tiempo.ahora();
        Optional<CodigoCorreo> pendiente = codigos
                .findFirstByUsuarioIdAndPropositoOrderByIdDesc(usuario.getId(), Proposito.CONFIRMAR_CORREO)
                .filter(c -> ReglasCodigosCorreo.estado(c.getVenceEn(), c.getUsadoEn(), c.getIntentos(), ahora)
                        == Estado.VIGENTE);
        return new MiCorreoDto(usuario.getEmail(), usuario.getEmail() != null && usuario.getEmailConfirmadoEn() != null,
                Tiempo.iso(usuario.getEmailConfirmadoEn()), pendiente.map(CodigoCorreo::getCorreo).orElse(null),
                pendiente.map(c -> Tiempo.iso(c.getVenceEn())).orElse(null), correo.configurado());
    }

    private String nombreRestaurante(Usuario usuario) {
        return restaurantes.findById(usuario.getRestauranteId()).map(Restaurante::getNombre).orElse("YUZU");
    }

    private static ResponseStatusException codigoMalo() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, MENSAJE_CODIGO_MALO);
    }
}
