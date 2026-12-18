package com.yuzu.backend.plataforma;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.CookieAuth;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Mi cuenta de la consola: cada SUPERADMIN ve y cambia lo suyo (solo SUPERADMIN llega aquí, ver SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma/cuenta")
public class CuentaPlataformaController {

    private final AdministradorPlataformaRepository administradores;
    private final PlataformaAuthService auth;
    private final CookieAuth cookieAuth;

    public CuentaPlataformaController(AdministradorPlataformaRepository administradores, PlataformaAuthService auth,
                                      CookieAuth cookieAuth) {
        this.administradores = administradores;
        this.auth = auth;
        this.cookieAuth = cookieAuth;
    }

    @GetMapping
    public CuentaPlataformaDto cuenta() {
        AdministradorPlataforma admin = administradores.findById(SesionActual.usuarioId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador no encontrado"));
        return dto(admin);
    }

    /**
     * Cambia la contraseña. Las otras sesiones abiertas de esta cuenta dejan de servir; esta sigue, con la cookie nueva
     * que va en la respuesta.
     */
    @PostMapping("/clave")
    public CuentaPlataformaDto cambiarClave(@Valid @RequestBody CambiarClaveRequest request,
                                            HttpServletResponse response) {
        PlataformaLoginResponse sesion = auth.cambiarClave(request);
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookieAuth.sesion(CookieAuth.COOKIE_PLATAFORMA, sesion.token(), sesion.expiraEnSegundos()).toString());
        return cuenta();
    }

    private static CuentaPlataformaDto dto(AdministradorPlataforma admin) {
        return new CuentaPlataformaDto(admin.getUsuario(), admin.getNombre(),
                admin.getClaveCambiadaEn() == null ? null : Tiempo.iso(admin.getClaveCambiadaEn()));
    }
}
