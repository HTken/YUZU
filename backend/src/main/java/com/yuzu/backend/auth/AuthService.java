package com.yuzu.backend.auth;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

@Service
public class AuthService {

    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final CodigosRespaldoService codigosRespaldo;
    private final PasswordEncoder passwordEncoder;
    private final EmisorSesion emisor;
    private final Sucursales sucursales;
    private final int maxIntentos;
    private final int minutosBloqueo;

    public AuthService(RestauranteRepository restaurantes,
                       UsuarioRepository usuarios,
                       CodigosRespaldoService codigosRespaldo,
                       PasswordEncoder passwordEncoder,
                       EmisorSesion emisor,
                       Sucursales sucursales,
                       @Value("${yuzu.seguridad.max-intentos:5}") int maxIntentos,
                       @Value("${yuzu.seguridad.minutos-bloqueo:15}") int minutosBloqueo) {
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.codigosRespaldo = codigosRespaldo;
        this.passwordEncoder = passwordEncoder;
        this.emisor = emisor;
        this.sucursales = sucursales;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
    }

    /**
     * Si el usuario tiene el 2FA activado y no mandó el código todavía, devuelve "falta el código" sin
     * tocar la cookie; el frontend vuelve a mandar esta misma petición con {@code codigoTotp} relleno.
     */
    public LoginResultado login(LoginRequest request) {
        Restaurante restaurante = restaurantes
                .findBySubdominio(request.subdominio().trim().toLowerCase())
                .orElseThrow(AuthService::credencialesInvalidas);

        Usuario usuario = buscarUsuario(restaurante, request.usuario().trim(), request.clave());

        LocalDateTime ahora = Tiempo.ahora();
        if (ReglasIntentosLogin.estaBloqueado(usuario.getBloqueadoHasta(), ahora)) {
            throw bloqueado(ReglasIntentosLogin.minutosRestantes(usuario.getBloqueadoHasta(), ahora));
        }

        if (!passwordEncoder.matches(request.clave(), usuario.getClaveHash())) {
            throw registrarIntentoFallido(usuario, ahora);
        }

        Integer codigosRestantes = null;
        if (requiere2FA(usuario)) {
            String codigo = request.codigoTotp();
            if (codigo == null || codigo.isBlank()) {
                return LoginResultado.requiere2FA();
            }
            // El código de 6 números de la app o, si perdió el celular, uno de sus códigos de respaldo (se gasta).
            if (!Totp.validar(usuario.getTotpSecret(), codigo.trim(), ahora.toEpochSecond(ZoneOffset.UTC))) {
                if (!codigosRespaldo.usarDeUsuario(usuario.getId(), codigo)) {
                    throw registrarIntentoFallido(usuario, ahora);
                }
                codigosRestantes = codigosRespaldo.restantesDeUsuario(usuario.getId());
            }
        }

        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        usuarios.save(usuario);

        return LoginResultado.completo(
                emisor.emitir(usuario, restaurante, sucursales.accesibles(usuario).size()), codigosRestantes);
    }

    /**
     * El usuario de ese restaurante o, si no lo hay, el dueño del grupo que entra con su misma cuenta a otra de sus
     * sucursales (un administrador de otra sucursal del grupo con la marca "todas las sucursales"). Si hubiera dos
     * dueños con el mismo usuario, se queda con el de la clave correcta.
     */
    private Usuario buscarUsuario(Restaurante restaurante, String nombre, String clave) {
        Optional<Usuario> propio = usuarios.findByRestauranteIdAndUsuario(restaurante.getId(), nombre)
                .filter(u -> u.isActivo() && !u.isSoporte());
        if (propio.isPresent()) {
            return propio.get();
        }
        List<Long> grupo = sucursales.idsDelGrupo(restaurante.getId());
        if (grupo.size() < 2) {
            throw credencialesInvalidas();
        }
        List<Usuario> duenos = usuarios.findByRestauranteIdInAndUsuarioAndRolAndActivoTrueAndTodasLasSucursalesTrue(
                grupo, nombre, "ADMIN");
        if (duenos.isEmpty()) {
            throw credencialesInvalidas();
        }
        return duenos.stream().filter(u -> passwordEncoder.matches(clave, u.getClaveHash())).findFirst()
                .orElse(duenos.get(0));
    }

    /** El 2FA es opcional y, por ahora, solo para administradores (ver CLAUDE.md). */
    private boolean requiere2FA(Usuario usuario) {
        return "ADMIN".equals(usuario.getRol()) && usuario.getTotpSecret() != null;
    }

    private ResponseStatusException registrarIntentoFallido(Usuario usuario, LocalDateTime ahora) {
        int intentos = ReglasIntentosLogin.siguienteIntento(usuario.getIntentosFallidos());
        usuario.setIntentosFallidos(intentos);
        if (ReglasIntentosLogin.debeBloquear(intentos, maxIntentos)) {
            usuario.setBloqueadoHasta(ReglasIntentosLogin.calcularBloqueoHasta(ahora, minutosBloqueo));
            usuarios.save(usuario);
            return bloqueado(minutosBloqueo);
        }
        usuarios.save(usuario);
        return credencialesInvalidas();
    }

    private static ResponseStatusException bloqueado(long minutos) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Demasiados intentos fallidos. Intenta de nuevo en " + minutos
                        + (minutos == 1 ? " minuto." : " minutos."));
    }

    private static ResponseStatusException credencialesInvalidas() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario o clave incorrectos");
    }
}
