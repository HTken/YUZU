package com.yuzu.backend.envivo;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.yuzu.backend.config.SesionActual;

import jakarta.servlet.http.HttpServletResponse;

/**
 * La conexión en vivo de las pantallas del restaurante. Cualquier usuario del restaurante la puede abrir (ver
 * SecurityConfig); el restaurante sale del token, así que solo recibe los avisos del suyo.
 */
@RestController
public class EventosController {

    private final CanalEnVivo canal;

    public EventosController(CanalEnVivo canal) {
        this.canal = canal;
    }

    @GetMapping(path = "/api/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter eventos(HttpServletResponse response) {
        Long restauranteId = SesionActual.restauranteId();
        Long usuarioId = SesionActual.usuarioId();
        String rol = SesionActual.rol();
        response.setHeader("Cache-Control", "no-cache");
        // Si algún día hay un nginx delante del backend: que no guarde los avisos en un búfer.
        response.setHeader("X-Accel-Buffering", "no");
        return canal.suscribir(restauranteId, usuarioId, rol);
    }
}
