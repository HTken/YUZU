package com.yuzu.backend.plataforma;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.CodigosRespaldoService;
import com.yuzu.backend.auth.ReglasIntentosLogin;
import com.yuzu.backend.auth.Totp;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

@Service
public class PlataformaAuthService {

    private static final Logger log = LoggerFactory.getLogger(PlataformaAuthService.class);

    private final AdministradorPlataformaRepository administradores;
    private final CodigosRespaldoService codigosRespaldo;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long minutos;
    private final int maxIntentos;
    private final int minutosBloqueo;

    public PlataformaAuthService(AdministradorPlataformaRepository administradores,
                                 CodigosRespaldoService codigosRespaldo,
                                 PasswordEncoder passwordEncoder,
                                 JwtEncoder jwtEncoder,
                                 @Value("${yuzu.jwt.minutos-plataforma:120}") long minutos,
                                 @Value("${yuzu.seguridad.max-intentos:5}") int maxIntentos,
                                 @Value("${yuzu.seguridad.minutos-bloqueo:15}") int minutosBloqueo) {
        this.administradores = administradores;
        this.codigosRespaldo = codigosRespaldo;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.minutos = minutos;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
    }

    public PlataformaLoginResultado login(PlataformaLoginRequest request) {
        AdministradorPlataforma admin = administradores.findByUsuario(request.usuario().trim())
                .filter(AdministradorPlataforma::isActivo)
                .orElseThrow(PlataformaAuthService::credencialesInvalidas);

        LocalDateTime ahora = Tiempo.ahora();
        if (ReglasIntentosLogin.estaBloqueado(admin.getBloqueadoHasta(), ahora)) {
            throw bloqueado(ReglasIntentosLogin.minutosRestantes(admin.getBloqueadoHasta(), ahora));
        }

        if (!passwordEncoder.matches(request.clave(), admin.getClaveHash())) {
            throw registrarIntentoFallido(admin, ahora);
        }

        Integer codigosRestantes = null;
        if (admin.getTotpSecret() != null) {
            String codigo = request.codigoTotp();
            if (codigo == null || codigo.isBlank()) {
                return PlataformaLoginResultado.requiere2FA();
            }
            // El código de 6 números de la app o, si perdió el celular, uno de sus códigos de respaldo (se gasta).
            if (!Totp.validar(admin.getTotpSecret(), codigo.trim(), ahora.toEpochSecond(ZoneOffset.UTC))) {
                if (!codigosRespaldo.usarDeAdministrador(admin.getId(), codigo)) {
                    throw registrarIntentoFallido(admin, ahora);
                }
                codigosRestantes = codigosRespaldo.restantesDeAdministrador(admin.getId());
            }
        }

        admin.setIntentosFallidos(0);
        admin.setBloqueadoHasta(null);
        administradores.save(admin);

        return PlataformaLoginResultado.completo(emitirSesion(admin), codigosRestantes);
    }

    /**
     * Cambia la contraseña del administrador de la sesión (Mi cuenta). Pide la actual: equivocarse cuenta como intento
     * fallido, igual que en el login. Sube la versión de la contraseña, así que sus otras sesiones abiertas dejan de
     * servir (ver {@link SesionConsolaInterceptor}); devuelve una sesión nueva para que la de quien la cambió siga.
     */
    public PlataformaLoginResponse cambiarClave(CambiarClaveRequest request) {
        AdministradorPlataforma admin = administradores.findById(SesionActual.usuarioId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador no encontrado"));

        LocalDateTime ahora = Tiempo.ahora();
        if (ReglasIntentosLogin.estaBloqueado(admin.getBloqueadoHasta(), ahora)) {
            throw bloqueado(ReglasIntentosLogin.minutosRestantes(admin.getBloqueadoHasta(), ahora));
        }
        if (!passwordEncoder.matches(request.claveActual(), admin.getClaveHash())) {
            int intentos = ReglasIntentosLogin.siguienteIntento(admin.getIntentosFallidos());
            admin.setIntentosFallidos(intentos);
            if (ReglasIntentosLogin.debeBloquear(intentos, maxIntentos)) {
                admin.setBloqueadoHasta(ReglasIntentosLogin.calcularBloqueoHasta(ahora, minutosBloqueo));
                administradores.save(admin);
                throw bloqueado(minutosBloqueo);
            }
            administradores.save(admin);
            int quedan = maxIntentos - intentos;
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es correcta. "
                    + (quedan == 1 ? "Te queda 1 intento" : "Te quedan " + quedan + " intentos")
                    + " antes de que tu cuenta se bloquee " + minutosBloqueo + " minutos.");
        }

        String problema = ReglasClaveSuperadmin.problemaClaveNueva(admin.getUsuario(), request.claveNueva());
        if (problema != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, problema);
        }
        if (passwordEncoder.matches(request.claveNueva(), admin.getClaveHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La contraseña nueva es igual a la actual. Elige una distinta.");
        }

        admin.setClaveHash(passwordEncoder.encode(request.claveNueva()));
        admin.setClaveVersion(ReglasClaveSuperadmin.siguienteVersion(admin.getClaveVersion()));
        admin.setClaveCambiadaEn(ahora);
        admin.setIntentosFallidos(0);
        administradores.save(admin);
        log.info("El administrador de la consola {} cambió su contraseña; sus otras sesiones se cerraron.",
                admin.getUsuario());
        return emitirSesion(admin);
    }

    /** El token de una sesión de la consola. Lleva la versión de la contraseña ("cv") para poder cerrarla si cambia. */
    private PlataformaLoginResponse emitirSesion(AdministradorPlataforma admin) {
        Instant emitido = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("yuzu")
                .issuedAt(emitido)
                .expiresAt(emitido.plus(minutos, ChronoUnit.MINUTES))
                .subject(String.valueOf(admin.getId()))
                .claim("tipo", "PLATAFORMA")
                .claim("rol", "SUPERADMIN")
                .claim("usuario", admin.getUsuario())
                .claim("cv", admin.getClaveVersion())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new PlataformaLoginResponse(token, minutos * 60, admin.getUsuario(), admin.getNombre());
    }

    private ResponseStatusException registrarIntentoFallido(AdministradorPlataforma admin, LocalDateTime ahora) {
        int intentos = ReglasIntentosLogin.siguienteIntento(admin.getIntentosFallidos());
        admin.setIntentosFallidos(intentos);
        if (ReglasIntentosLogin.debeBloquear(intentos, maxIntentos)) {
            admin.setBloqueadoHasta(ReglasIntentosLogin.calcularBloqueoHasta(ahora, minutosBloqueo));
            administradores.save(admin);
            return bloqueado(minutosBloqueo);
        }
        administradores.save(admin);
        return credencialesInvalidas();
    }

    private static ResponseStatusException bloqueado(long minutos) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Demasiados intentos fallidos. Intenta de nuevo en " + minutos
                        + (minutos == 1 ? " minuto." : " minutos."));
    }

    private static ResponseStatusException credencialesInvalidas() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
    }
}
