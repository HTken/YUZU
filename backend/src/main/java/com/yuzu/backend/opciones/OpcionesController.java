package com.yuzu.backend.opciones;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Leer: cualquier usuario del restaurante (el mozo elige al pedir). Cambiar: solo ADMIN (ver SecurityConfig). */
@RestController
@RequestMapping("/api/opciones")
public class OpcionesController {

    private final OpcionesService servicio;

    public OpcionesController(OpcionesService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<GrupoDto> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<GrupoDto> crear(@Valid @RequestBody GrupoRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public List<GrupoDto> actualizar(@PathVariable Long id, @Valid @RequestBody GrupoRequest request) {
        return servicio.actualizar(id, request);
    }

    @DeleteMapping("/{id}")
    public List<GrupoDto> eliminar(@PathVariable Long id) {
        return servicio.eliminar(id);
    }
}
