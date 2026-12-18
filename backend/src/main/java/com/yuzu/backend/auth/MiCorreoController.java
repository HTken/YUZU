package com.yuzu.backend.auth;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Configuración > Seguridad: el correo de la cuenta propia, con el que se recupera la contraseña. Va bajo
 * /api/usuarios, así que solo llega un administrador (ver SecurityConfig).
 */
@RestController
@RequestMapping("/api/usuarios/mi-correo")
public class MiCorreoController {

    private final CodigosCorreoService servicio;

    public MiCorreoController(CodigosCorreoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public MiCorreoDto miCorreo() {
        return servicio.miCorreo();
    }

    /** Manda un código a ese correo; no se guarda en la cuenta hasta confirmarlo. */
    @PostMapping("/codigo")
    public MiCorreoDto pedirCodigo(@Valid @RequestBody RecuperarClaveRequests.PedirCodigoCorreo request) {
        return servicio.pedirConfirmacion(request.correo());
    }

    @PostMapping("/confirmar")
    public MiCorreoDto confirmar(@Valid @RequestBody RecuperarClaveRequests.ConfirmarCorreo request) {
        return servicio.confirmar(request.codigo());
    }
}
