package com.yuzu.backend.soporte;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.auth.LoginResponse;
import com.yuzu.backend.auth.SesionDto;
import com.yuzu.backend.config.CookieAuth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** El soporte de YUZU: lo de la consola (solo SUPERADMIN) y la entrada desde la página del cliente (con el código). */
@RestController
@RequestMapping("/api")
public class SoporteController {

    private final SoporteService servicio;
    private final CookieAuth cookieAuth;

    public SoporteController(SoporteService servicio, CookieAuth cookieAuth) {
        this.servicio = servicio;
        this.cookieAuth = cookieAuth;
    }

    @PostMapping("/plataforma/restaurantes/{id}/soporte")
    public SoporteDto preparar(@PathVariable Long id) {
        return servicio.preparar(id);
    }

    @GetMapping("/plataforma/soporte/accesos")
    public List<AccesoSoporteDto> historial() {
        return servicio.historial();
    }

    @PostMapping("/auth/soporte")
    public SesionDto entrar(@Valid @RequestBody EntrarSoporteRequest request, HttpServletResponse response) {
        LoginResponse r = servicio.entrar(request.codigo());
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookieAuth.sesionDeSucursal(r.subdominio(), r.token(), r.expiraEnSegundos()).toString());
        return r.sesion();
    }
}
