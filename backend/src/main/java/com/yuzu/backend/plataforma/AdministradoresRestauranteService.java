package com.yuzu.backend.plataforma;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.CodigosRespaldoService;
import com.yuzu.backend.auth.ReglasIntentosLogin;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Desde la consola de YUZU: los administradores de un restaurante y quitarle el 2FA al que perdió su celular (y no
 * tiene sus códigos de respaldo). Queda anotado quién lo quitó y cuándo, y el administrador lo ve en su pantalla.
 */
@Service
public class AdministradoresRestauranteService {

    private static final Logger log = LoggerFactory.getLogger(AdministradoresRestauranteService.class);
    private static final String ROL_ADMIN = "ADMIN";

    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final CodigosRespaldoService codigosRespaldo;

    public AdministradoresRestauranteService(RestauranteRepository restaurantes, UsuarioRepository usuarios,
                                             CodigosRespaldoService codigosRespaldo) {
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.codigosRespaldo = codigosRespaldo;
    }

    @Transactional(readOnly = true)
    public List<AdministradorRestauranteDto> listar(Long restauranteId) {
        existeRestaurante(restauranteId);
        LocalDateTime ahora = Tiempo.ahora();
        return usuarios.findByRestauranteIdAndSoporteFalseOrderByNombreAsc(restauranteId).stream()
                .filter(u -> ROL_ADMIN.equals(u.getRol()))
                .map(u -> dto(u, ahora))
                .toList();
    }

    /** Le quita el 2FA (y sus códigos de respaldo) y, de paso, lo desbloquea si estaba bloqueado por intentos fallidos. */
    @Transactional
    public AdministradorRestauranteDto quitarDosFactores(Long restauranteId, Long usuarioId) {
        existeRestaurante(restauranteId);
        Usuario usuario = usuarios.findByIdAndRestauranteId(usuarioId, restauranteId)
                .filter(u -> ROL_ADMIN.equals(u.getRol()) && !u.isSoporte())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador no encontrado"));
        if (usuario.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    usuario.getNombre() + " no tiene activada la verificación en dos pasos: ya puede entrar solo con "
                            + "su usuario y clave.");
        }
        LocalDateTime ahora = Tiempo.ahora();
        usuario.setTotpSecret(null);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        usuario.setDosFactoresQuitadoEn(ahora);
        usuario.setDosFactoresQuitadoPor(SesionActual.usuario());
        usuarios.save(usuario);
        codigosRespaldo.borrarDeUsuario(usuario.getId());
        log.info("{} quitó el 2FA de {} (usuario {}) del restaurante {}", SesionActual.usuario(), usuario.getUsuario(),
                usuario.getId(), restauranteId);
        return dto(usuario, ahora);
    }

    private AdministradorRestauranteDto dto(Usuario u, LocalDateTime ahora) {
        boolean dosFactores = u.getTotpSecret() != null;
        boolean bloqueado = ReglasIntentosLogin.estaBloqueado(u.getBloqueadoHasta(), ahora);
        return new AdministradorRestauranteDto(u.getId(), u.getUsuario(), u.getNombre(), u.getEmail(), u.isActivo(),
                dosFactores, dosFactores ? codigosRespaldo.restantesDeUsuario(u.getId()) : 0,
                bloqueado ? Tiempo.iso(u.getBloqueadoHasta()) : null,
                u.getDosFactoresQuitadoEn() == null ? null : Tiempo.iso(u.getDosFactoresQuitadoEn()),
                u.getDosFactoresQuitadoPor(), u.getEmail() != null && u.getEmailConfirmadoEn() != null);
    }

    private void existeRestaurante(Long restauranteId) {
        if (!restaurantes.existsById(restauranteId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado");
        }
    }
}
