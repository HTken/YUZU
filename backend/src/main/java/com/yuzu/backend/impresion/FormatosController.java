package com.yuzu.backend.impresion;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Cómo salen los documentos y el logo: todos los ven, solo el administrador los cambia (ver SecurityConfig). */
@RestController
@RequestMapping("/api/formatos")
public class FormatosController {

    private final FormatosService servicio;

    public FormatosController(FormatosService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public FormatosDto todos() {
        return servicio.todos();
    }

    @PutMapping("/{documento}")
    public FormatosDto guardar(@PathVariable String documento, @RequestBody FormatoRequest request) {
        return servicio.guardar(documento, request);
    }

    @PostMapping("/logo")
    public LogoDto subirLogo(@RequestParam(name = "logo", required = false) MultipartFile logo) throws IOException {
        if (logo == null || logo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige una imagen para el logo");
        }
        return servicio.subirLogo(logo.getBytes());
    }

    @DeleteMapping("/logo")
    public LogoDto quitarLogo() {
        return servicio.quitarLogo();
    }
}
