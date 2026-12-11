package com.yuzu.backend.plataforma;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Solo SUPERADMIN llega aquí (regla de /api/plataforma/** en SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma/restaurantes/{restauranteId}/administradores")
public class AdministradoresRestauranteController {

    private final AdministradoresRestauranteService servicio;

    public AdministradoresRestauranteController(AdministradoresRestauranteService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<AdministradorRestauranteDto> listar(@PathVariable Long restauranteId) {
        return servicio.listar(restauranteId);
    }

    @PostMapping("/{usuarioId}/quitar-2fa")
    public AdministradorRestauranteDto quitarDosFactores(@PathVariable Long restauranteId,
                                                         @PathVariable Long usuarioId) {
        return servicio.quitarDosFactores(restauranteId, usuarioId);
    }
}
