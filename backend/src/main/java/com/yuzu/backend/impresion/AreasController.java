package com.yuzu.backend.impresion;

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

/** Las áreas de preparación. Verlas es de cualquier usuario del local; cambiarlas, del administrador. */
@RestController
@RequestMapping("/api/areas")
public class AreasController {

    private final AreasService servicio;

    public AreasController(AreasService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<AreaDto> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<AreaDto> crear(@RequestBody AreaRequest request) {
        return servicio.crear(request);
    }

    @PutMapping("/{id}")
    public List<AreaDto> cambiar(@PathVariable Long id, @RequestBody AreaRequest request) {
        return servicio.cambiar(id, request);
    }
}
