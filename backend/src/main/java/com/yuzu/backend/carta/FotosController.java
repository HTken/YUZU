package com.yuzu.backend.carta;

import java.io.IOException;
import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las fotos de los platos. Verlas es público (la carta no tiene sesión); subirlas y quitarlas es del administrador (cae
 * en la regla de /api/productos/** de SecurityConfig).
 */
@RestController
public class FotosController {

    private final FotosService servicio;

    public FotosController(FotosService servicio) {
        this.servicio = servicio;
    }

    /** La foto. Su clave cambia con cada foto nueva, así que el navegador la puede guardar por un año. */
    @GetMapping("/api/fotos/{clave}")
    public ResponseEntity<byte[]> foto(@PathVariable String clave) {
        ProductoFoto foto = servicio.porClave(clave)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto no encontrada"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(foto.getTipo()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(foto.getDatos());
    }

    @PostMapping("/api/productos/{id}/foto")
    public FotoDto subir(@PathVariable Long id, @RequestParam(name = "foto", required = false) MultipartFile foto)
            throws IOException {
        if (foto == null || foto.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige una foto");
        }
        ReglasFotos.exigirPeso(foto.getSize());
        return servicio.subir(id, foto.getBytes());
    }

    @DeleteMapping("/api/productos/{id}/foto")
    public FotoDto quitar(@PathVariable Long id) {
        return servicio.quitar(id);
    }
}
