package com.yuzu.backend.plataforma;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Solo SUPERADMIN llega aquí (regla de /api/plataforma/** en SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma/planes")
public class PlanesController {

    private final PlanesService servicio;

    public PlanesController(PlanesService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<PlanDto> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanDto crear(@RequestBody PlanRequest request) {
        return servicio.crear(request);
    }

    /** Qué pasaría al guardar (no cambia nada): para avisar antes de guardar. */
    @PostMapping("/{id}/impacto")
    public ImpactoPlanDto impacto(@PathVariable Long id, @RequestBody PlanRequest request) {
        return servicio.impacto(id, request);
    }

    @PutMapping("/{id}")
    public ResultadoPlanDto actualizar(@PathVariable Long id, @RequestBody PlanRequest request) {
        return servicio.actualizar(id, request);
    }

    /** Reintenta cancelar en Culqi los cobros automáticos que quedaron con el precio anterior. */
    @PostMapping("/{id}/cancelar-cobros")
    public ResultadoPlanDto cancelarCobros(@PathVariable Long id) {
        return servicio.cancelarCobrosPendientes(id);
    }
}
