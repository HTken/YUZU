package com.yuzu.backend.plataforma;

import java.time.ZoneOffset;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.CodigosRespaldoDto;
import com.yuzu.backend.auth.CodigosRespaldoService;
import com.yuzu.backend.auth.Totp;
import com.yuzu.backend.auth.TotpActivarRequest;
import com.yuzu.backend.auth.TotpEstadoDto;
import com.yuzu.backend.auth.TotpSetupDto;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** El 2FA lo activa o desactiva cada administrador de plataforma para su propia cuenta. */
@Service
public class PlataformaDosFactoresService {

    private final AdministradorPlataformaRepository administradores;
    private final CodigosRespaldoService codigosRespaldo;

    public PlataformaDosFactoresService(AdministradorPlataformaRepository administradores,
                                        CodigosRespaldoService codigosRespaldo) {
        this.administradores = administradores;
        this.codigosRespaldo = codigosRespaldo;
    }

    public TotpEstadoDto estado() {
        AdministradorPlataforma admin = actual();
        boolean activo = admin.getTotpSecret() != null;
        return TotpEstadoDto.de(activo, activo ? codigosRespaldo.restantesDeAdministrador(admin.getId()) : 0);
    }

    /**
     * Genera un secreto nuevo; todavía no se guarda hasta que se confirme con {@link #activar}. En la app autenticadora
     * la cuenta se verá como "YUZU (usuario · Consola)".
     */
    public TotpSetupDto iniciar() {
        AdministradorPlataforma admin = actual();
        String secreto = Totp.generarSecreto();
        return new TotpSetupDto(secreto, Totp.otpauthUrl(admin.getUsuario() + " · Consola", secreto));
    }

    /** Lo activa y le entrega sus 10 códigos de respaldo (se muestran una sola vez). */
    @Transactional
    public CodigosRespaldoDto activar(TotpActivarRequest request) {
        AdministradorPlataforma admin = actual();
        long ahora = Tiempo.ahora().toEpochSecond(ZoneOffset.UTC);
        if (!Totp.validar(request.secreto(), request.codigo().trim(), ahora)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El código no coincide. Revisa la hora de tu celular e inténtalo de nuevo.");
        }
        admin.setTotpSecret(request.secreto());
        administradores.save(admin);
        return new CodigosRespaldoDto(codigosRespaldo.nuevosDeAdministrador(admin.getId()));
    }

    /** Códigos de respaldo nuevos: los anteriores (usados o no) dejan de servir. */
    @Transactional
    public CodigosRespaldoDto nuevosCodigos() {
        AdministradorPlataforma admin = actual();
        if (admin.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Primero activa la verificación en dos pasos: los códigos de respaldo vienen con ella.");
        }
        return new CodigosRespaldoDto(codigosRespaldo.nuevosDeAdministrador(admin.getId()));
    }

    @Transactional
    public TotpEstadoDto desactivar() {
        AdministradorPlataforma admin = actual();
        admin.setTotpSecret(null);
        administradores.save(admin);
        codigosRespaldo.borrarDeAdministrador(admin.getId());
        return TotpEstadoDto.de(false, 0);
    }

    private AdministradorPlataforma actual() {
        return administradores.findById(SesionActual.usuarioId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador no encontrado"));
    }
}
