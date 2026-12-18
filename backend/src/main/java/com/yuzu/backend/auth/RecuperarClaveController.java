package com.yuzu.backend.auth;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** "Olvidé mi contraseña": público, sin sesión (ver SecurityConfig y CookieBearerTokenResolver). */
@RestController
@RequestMapping("/api/auth/recuperar")
public class RecuperarClaveController {

    private final CodigosCorreoService servicio;

    public RecuperarClaveController(CodigosCorreoService servicio) {
        this.servicio = servicio;
    }

    /** Siempre responde lo mismo, exista o no el usuario. */
    @PostMapping("/pedir")
    public RecuperarClaveRequests.Mensaje pedir(@Valid @RequestBody RecuperarClaveRequests.Pedir request) {
        return new RecuperarClaveRequests.Mensaje(servicio.pedirRecuperacion(request.subdominio(), request.usuario()));
    }

    @PostMapping("/cambiar")
    public RecuperarClaveRequests.Mensaje cambiar(@Valid @RequestBody RecuperarClaveRequests.Cambiar request) {
        servicio.recuperar(request.subdominio(), request.usuario(), request.codigo(), request.claveNueva());
        return new RecuperarClaveRequests.Mensaje("Listo: ya puedes entrar con tu contraseña nueva.");
    }
}
