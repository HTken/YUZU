package com.yuzu.backend.auth;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yuzu.backend.config.Tiempo;

/**
 * Los códigos de respaldo del 2FA de cada cuenta: los de un administrador de restaurante (usuario) y los de un
 * administrador de la consola de YUZU se guardan en la misma tabla, cada uno con su columna.
 */
@Service
public class CodigosRespaldoService {

    private final CodigoRespaldoRepository codigos;
    private final SecureRandom aleatorio = new SecureRandom();

    public CodigosRespaldoService(CodigoRespaldoRepository codigos) {
        this.codigos = codigos;
    }

    /** Borra los que tenía (usados o no) y le da 10 nuevos. Devuelve los códigos para mostrarlos una sola vez. */
    @Transactional
    public List<String> nuevosDeUsuario(Long usuarioId) {
        codigos.borrarDeUsuario(usuarioId);
        return guardarNuevos(usuarioId, null);
    }

    @Transactional
    public List<String> nuevosDeAdministrador(Long administradorId) {
        codigos.borrarDeAdministrador(administradorId);
        return guardarNuevos(null, administradorId);
    }

    /** Si lo escrito es uno de sus códigos sin usar, lo gasta y devuelve true. */
    @Transactional
    public boolean usarDeUsuario(Long usuarioId, String escrito) {
        String normalizado = ReglasCodigosRespaldo.normalizar(escrito);
        return normalizado != null
                && codigos.usarDeUsuario(usuarioId, ReglasCodigosRespaldo.huella(normalizado), Tiempo.ahora()) == 1;
    }

    @Transactional
    public boolean usarDeAdministrador(Long administradorId, String escrito) {
        String normalizado = ReglasCodigosRespaldo.normalizar(escrito);
        return normalizado != null
                && codigos.usarDeAdministrador(administradorId, ReglasCodigosRespaldo.huella(normalizado),
                        Tiempo.ahora()) == 1;
    }

    @Transactional(readOnly = true)
    public int restantesDeUsuario(Long usuarioId) {
        return (int) codigos.countByUsuarioIdAndUsadoEnIsNull(usuarioId);
    }

    @Transactional(readOnly = true)
    public int restantesDeAdministrador(Long administradorId) {
        return (int) codigos.countByAdministradorIdAndUsadoEnIsNull(administradorId);
    }

    @Transactional
    public void borrarDeUsuario(Long usuarioId) {
        codigos.borrarDeUsuario(usuarioId);
    }

    @Transactional
    public void borrarDeAdministrador(Long administradorId) {
        codigos.borrarDeAdministrador(administradorId);
    }

    private List<String> guardarNuevos(Long usuarioId, Long administradorId) {
        List<String> nuevos = ReglasCodigosRespaldo.generar(aleatorio);
        LocalDateTime ahora = Tiempo.ahora();
        for (String codigo : nuevos) {
            CodigoRespaldo fila = new CodigoRespaldo();
            fila.setUsuarioId(usuarioId);
            fila.setAdministradorId(administradorId);
            fila.setCodigoHash(ReglasCodigosRespaldo.huella(ReglasCodigosRespaldo.normalizar(codigo)));
            fila.setCreadoEn(ahora);
            codigos.save(fila);
        }
        return nuevos;
    }
}
