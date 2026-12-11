package com.yuzu.backend.carta;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Los avisos de las mesas para el personal: administrador, cajero y mozo (ver SecurityConfig). */
@RestController
@RequestMapping("/api/llamadas")
public class LlamadasController {

    private final LlamadasService servicio;

    public LlamadasController(LlamadasService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<LlamadaDto> pendientes() {
        return servicio.pendientes();
    }

    /** "Voy": el aviso desaparece de todas las pantallas. Devuelve los que siguen pendientes. */
    @PostMapping("/{id}/atender")
    public List<LlamadaDto> atender(@PathVariable Long id) {
        return servicio.atender(id);
    }
}
