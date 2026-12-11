package com.yuzu.backend.plataforma;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.auth.CodigosRespaldoDto;
import com.yuzu.backend.auth.TotpActivarRequest;
import com.yuzu.backend.auth.TotpEstadoDto;
import com.yuzu.backend.auth.TotpSetupDto;

import jakarta.validation.Valid;

/** Solo SUPERADMIN llega aquí (ver SecurityConfig): cada quien activa su propio 2FA. */
@RestController
@RequestMapping("/api/plataforma/2fa")
public class PlataformaDosFactoresController {

    private final PlataformaDosFactoresService servicio;

    public PlataformaDosFactoresController(PlataformaDosFactoresService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public TotpEstadoDto estado() {
        return servicio.estado();
    }

    @PostMapping("/iniciar")
    public TotpSetupDto iniciar() {
        return servicio.iniciar();
    }

    /** Lo activa y devuelve los 10 códigos de respaldo (se muestran una sola vez). */
    @PostMapping("/activar")
    public CodigosRespaldoDto activar(@Valid @RequestBody TotpActivarRequest request) {
        return servicio.activar(request);
    }

    /** Códigos de respaldo nuevos (los anteriores dejan de servir). */
    @PostMapping("/codigos-respaldo")
    public CodigosRespaldoDto nuevosCodigos() {
        return servicio.nuevosCodigos();
    }

    @PostMapping("/desactivar")
    public TotpEstadoDto desactivar() {
        return servicio.desactivar();
    }
}
