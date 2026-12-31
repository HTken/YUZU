package com.yuzu.backend.inventario;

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

/** Verlas: quien ve el inventario. Cambiarlas: solo el administrador (reglas de /api/inventario en SecurityConfig). */
@RestController
@RequestMapping("/api/inventario/categorias")
public class CategoriasInsumoController {

    private final CategoriasInsumoService servicio;

    public CategoriasInsumoController(CategoriasInsumoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<CategoriaInsumoDto> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<CategoriaInsumoDto> crear(@Valid @RequestBody CategoriaInsumoRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public List<CategoriaInsumoDto> actualizar(@PathVariable Long id,
                                               @Valid @RequestBody CategoriaInsumoRequest request) {
        return servicio.actualizar(id, request);
    }

    @DeleteMapping("/{id}")
    public List<CategoriaInsumoDto> eliminar(@PathVariable Long id) {
        return servicio.eliminar(id);
    }
}
