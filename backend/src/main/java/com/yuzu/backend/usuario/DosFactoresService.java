package com.yuzu.backend.usuario;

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
import com.yuzu.backend.restaurante.RestauranteRepository;

/** El 2FA lo activa o desactiva cada administrador para su propia cuenta. */
@Service
public class DosFactoresService {

    private final UsuarioRepository usuarios;
    private final RestauranteRepository restaurantes;
    private final CodigosRespaldoService codigosRespaldo;

    public DosFactoresService(UsuarioRepository usuarios, RestauranteRepository restaurantes,
                              CodigosRespaldoService codigosRespaldo) {
        this.usuarios = usuarios;
        this.restaurantes = restaurantes;
        this.codigosRespaldo = codigosRespaldo;
    }

    public TotpEstadoDto estado() {
        Usuario usuario = usuarioActual();
        boolean activo = usuario.getTotpSecret() != null;
        return new TotpEstadoDto(activo, activo ? codigosRespaldo.restantesDeUsuario(usuario.getId()) : 0,
                usuario.getDosFactoresQuitadoEn() == null ? null : Tiempo.iso(usuario.getDosFactoresQuitadoEn()),
                usuario.getDosFactoresQuitadoPor());
    }

    /**
     * Genera un secreto nuevo; todavía no se guarda hasta que se confirme con {@link #activar}. En la app autenticadora
     * la cuenta se verá como "YUZU (admin · Nombre del restaurante)".
     */
    public TotpSetupDto iniciar() {
        Usuario usuario = usuarioActual();
        String local = restaurantes.findById(usuario.getRestauranteId()).map(r -> r.getNombre()).orElse("");
        String cuenta = local.isBlank() ? usuario.getUsuario() : usuario.getUsuario() + " · " + local;
        String secreto = Totp.generarSecreto();
        return new TotpSetupDto(secreto, Totp.otpauthUrl(cuenta, secreto));
    }

    /** Lo activa y le entrega sus 10 códigos de respaldo (se muestran una sola vez). */
    @Transactional
    public CodigosRespaldoDto activar(TotpActivarRequest request) {
        Usuario usuario = usuarioActual();
        long ahora = Tiempo.ahora().toEpochSecond(ZoneOffset.UTC);
        if (!Totp.validar(request.secreto(), request.codigo().trim(), ahora)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El código no coincide. Revisa la hora de tu celular e inténtalo de nuevo.");
        }
        usuario.setTotpSecret(request.secreto());
        usuario.setDosFactoresQuitadoEn(null);
        usuario.setDosFactoresQuitadoPor(null);
        usuarios.save(usuario);
        return new CodigosRespaldoDto(codigosRespaldo.nuevosDeUsuario(usuario.getId()));
    }

    /** Códigos de respaldo nuevos: los anteriores (usados o no) dejan de servir. */
    @Transactional
    public CodigosRespaldoDto nuevosCodigos() {
        Usuario usuario = usuarioActual();
        if (usuario.getTotpSecret() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Primero activa la verificación en dos pasos: los códigos de respaldo vienen con ella.");
        }
        return new CodigosRespaldoDto(codigosRespaldo.nuevosDeUsuario(usuario.getId()));
    }

    @Transactional
    public TotpEstadoDto desactivar() {
        Usuario usuario = usuarioActual();
        usuario.setTotpSecret(null);
        usuarios.save(usuario);
        codigosRespaldo.borrarDeUsuario(usuario.getId());
        return TotpEstadoDto.de(false, 0);
    }

    private Usuario usuarioActual() {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }
}
