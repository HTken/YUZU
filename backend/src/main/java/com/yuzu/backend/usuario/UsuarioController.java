package com.yuzu.backend.usuario;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.auth.LoginResponse;
import com.yuzu.backend.config.CookieAuth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Solo los administradores llegan aquí (ver SecurityConfig). */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService servicio;
    private final CookieAuth cookieAuth;

    public UsuarioController(UsuarioService servicio, CookieAuth cookieAuth) {
        this.servicio = servicio;
        this.cookieAuth = cookieAuth;
    }

    @GetMapping
    public List<UsuarioDto> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioDto crear(@Valid @RequestBody UsuarioCrearRequest request) {
        return servicio.crear(request);
    }

    /** Si el administrador se cambió su propia contraseña, su pestaña recibe la cookie nueva y sigue dentro. */
    @PutMapping("/{id}")
    public UsuarioDto actualizar(@PathVariable Long id, @Valid @RequestBody UsuarioActualizarRequest request,
                                 HttpServletResponse response) {
        UsuarioService.Actualizado resultado = servicio.actualizar(id, request);
        LoginResponse sesion = resultado.sesionNueva();
        if (sesion != null) {
            response.addHeader(HttpHeaders.SET_COOKIE,
                    cookieAuth.sesionDeSucursal(sesion.subdominio(), sesion.token(), sesion.expiraEnSegundos())
                            .toString());
        }
        return resultado.usuario();
    }
}
