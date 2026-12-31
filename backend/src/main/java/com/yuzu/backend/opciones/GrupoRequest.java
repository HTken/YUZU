package com.yuzu.backend.opciones;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** Un grupo completo: se guarda de una vez. Las opciones que ya no vienen se eliminan. */
public record GrupoRequest(
        String nombre,
        Integer minimo,
        Integer maximo,
        @NotEmpty(message = "Agrega al menos una opción")
        @Size(max = ReglasOpciones.MAXIMO_OPCIONES, message = "Un grupo puede tener hasta 30 opciones")
        List<Linea> opciones,
        @Size(max = 1000, message = "Son demasiados platos")
        List<Long> productoIds) {

    /** id null = una opción nueva. activo null = disponible. */
    public record Linea(Long id, String nombre, BigDecimal precio, Boolean activo) {
    }
}
