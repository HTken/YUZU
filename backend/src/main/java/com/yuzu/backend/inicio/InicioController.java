package com.yuzu.backend.inicio;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lo que el resumen de Inicio no puede sacar de otras pantallas. Cualquiera con sesión: no lleva montos. */
@RestController
@RequestMapping("/api/inicio")
public class InicioController {

    private final InicioService inicio;

    public InicioController(InicioService inicio) {
        this.inicio = inicio;
    }

    @GetMapping("/cocina")
    public CocinaHoyDto cocina() {
        return inicio.cocinaHoy();
    }
}
