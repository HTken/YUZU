package com.yuzu.backend.reserva;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reservas de mesas: administrador, cajero y mozo (ver SecurityConfig). */
@RestController
@RequestMapping("/api/reservas")
public class ReservasController {

    private final ReservasService servicio;

    public ReservasController(ReservasService servicio) {
        this.servicio = servicio;
    }

    /** Las reservas de un día de Lima ({@code ?fecha=2026-12-12}); sin fecha, las de hoy. */
    @GetMapping
    public List<ReservaDto> delDia(@RequestParam(required = false) String fecha) {
        return servicio.delDia(fecha);
    }

    /** Las reservas que ahora mismo se ven en el mapa de mesas (desde 1 hora antes hasta 15 minutos después). */
    @GetMapping("/mapa")
    public List<ReservaDto> enElMapa() {
        return servicio.enElMapa();
    }

    @PostMapping
    public ReservaDto crear(@RequestBody ReservaRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public ReservaDto editar(@PathVariable Long id, @RequestBody ReservaRequest request) {
        return servicio.editar(id, request);
    }

    @PostMapping("/{id}/estado")
    public ReservaDto cambiarEstado(@PathVariable Long id, @RequestBody EstadoReservaRequest request) {
        return servicio.cambiarEstado(id, request.estado());
    }

    /** Llegó el cliente: se abre su cuenta en la mesa (y se juntan las demás mesas de la reserva). */
    @PostMapping("/{id}/llego")
    public LlegoDto llego(@PathVariable Long id, @RequestBody(required = false) LlegoRequest request) {
        return servicio.llego(id, request == null ? List.of() : request.mesaIds());
    }
}
