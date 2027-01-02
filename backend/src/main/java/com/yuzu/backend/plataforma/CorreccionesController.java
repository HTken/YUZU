package com.yuzu.backend.plataforma;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Pagos de cada restaurante y correcciones (solo SUPERADMIN, ver SecurityConfig). */
@RestController
@RequestMapping("/api/plataforma")
public class CorreccionesController {

    private final CorreccionesService servicio;
    private final PlanesService planes;

    public CorreccionesController(CorreccionesService servicio, PlanesService planes) {
        this.servicio = servicio;
        this.planes = planes;
    }

    @GetMapping("/restaurantes/{id}/pagos")
    public HistorialPagosDto pagos(@PathVariable Long id) {
        return servicio.historialDe(id);
    }

    @PutMapping("/pagos/{pagoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void corregir(@PathVariable Long pagoId, @Valid @RequestBody CorregirPagoRequest datos) {
        Long conOtroPlan = servicio.corregir(pagoId, datos);
        // Como al cambiar de plan: si tenía cobro automático con otro monto, se cancela (fuera de la transacción).
        if (conOtroPlan != null) {
            planes.alCambiarDePlan(conOtroPlan);
        }
    }

    @PostMapping("/pagos/{pagoId}/anular")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void anular(@PathVariable Long pagoId, @Valid @RequestBody AnularPagoRequest datos) {
        servicio.anular(pagoId, datos.motivo());
    }

    @PutMapping("/restaurantes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable Long id, @Valid @RequestBody EditarRestauranteRequest datos) {
        servicio.editar(id, datos);
    }

    @PutMapping("/restaurantes/{id}/vencimiento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void vencimiento(@PathVariable Long id, @Valid @RequestBody AjustarVencimientoRequest datos) {
        servicio.ajustarVencimiento(id, datos);
    }
}
