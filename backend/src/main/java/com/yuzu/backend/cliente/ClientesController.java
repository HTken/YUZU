package com.yuzu.backend.cliente;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Clientes frecuentes y su programa de puntos. Permisos en SecurityConfig. */
@RestController
@RequestMapping("/api/clientes")
public class ClientesController {

    private final ClientesService servicio;

    public ClientesController(ClientesService servicio) {
        this.servicio = servicio;
    }

    /** Busca por DNI o por nombre; sin texto, los últimos registrados o cambiados. */
    @GetMapping
    public List<ClienteDto> buscar(@RequestParam(name = "buscar", required = false) String buscar) {
        return servicio.buscar(buscar);
    }

    @GetMapping("/programa")
    public ProgramaPuntosDto programa() {
        return servicio.programa();
    }

    /** Solo el administrador. */
    @PutMapping("/programa")
    public ProgramaPuntosDto guardarPrograma(@Valid @RequestBody ProgramaPuntosRequest request) {
        return servicio.guardarPrograma(request);
    }

    @GetMapping("/{id}")
    public ClienteDetalleDto obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClienteDto crear(@Valid @RequestBody ClienteRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public ClienteDto actualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequest request) {
        return servicio.actualizar(id, request);
    }

    /** Ajustar puntos a mano: solo el administrador. */
    @PostMapping("/{id}/ajustes")
    public ClienteDetalleDto ajustar(@PathVariable Long id, @Valid @RequestBody AjustePuntosRequest request) {
        return servicio.ajustar(id, request);
    }
}
