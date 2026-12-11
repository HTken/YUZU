package com.yuzu.backend.plataforma;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Solo SUPERADMIN llega aquí (regla de /api/plataforma/** en SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma/metricas")
public class MetricasController {

    private final MetricasService servicio;

    public MetricasController(MetricasService servicio) {
        this.servicio = servicio;
    }

    /** ?meses=12 (6, 12 o 24; por defecto 12): la serie mes a mes y cómo está hoy. */
    @GetMapping
    public MetricasDto metricas(@RequestParam(required = false) Integer meses) {
        return servicio.metricas(meses);
    }
}
