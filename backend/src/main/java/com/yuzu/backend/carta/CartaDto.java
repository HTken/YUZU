package com.yuzu.backend.carta;

import java.math.BigDecimal;
import java.util.List;

/**
 * La carta pública de una mesa: el local, la mesa y los platos activos por categoría. {@code foto} es la ruta de la
 * foto en la API (/api/fotos/...), o null.
 */
public record CartaDto(String restaurante, String mesa, String direccion, String telefono,
                       List<CategoriaCartaDto> categorias) {

    public record CategoriaCartaDto(Long id, String nombre, List<ProductoCartaDto> productos) {
    }

    public record ProductoCartaDto(Long id, String nombre, String descripcion, BigDecimal precio, String foto,
                                   List<GrupoCartaDto> opciones) {
    }

    /** Un grupo de toppings u opciones que se puede pedir con el plato. */
    public record GrupoCartaDto(String nombre, int minimo, int maximo, List<OpcionCartaDto> opciones) {
    }

    public record OpcionCartaDto(String nombre, BigDecimal precio) {
    }
}
