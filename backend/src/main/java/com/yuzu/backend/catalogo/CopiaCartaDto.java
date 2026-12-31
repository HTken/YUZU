package com.yuzu.backend.catalogo;

/** Lo que se copió de la carta de otra sucursal, y el aviso de lo que no (o null si se copió todo). */
public record CopiaCartaDto(
        String desde,
        int categorias,
        int productos,
        int fotos,
        int insumos,
        int recetas,
        /** Grupos de toppings creados en la sucursal. */
        int gruposDeOpciones,
        String aviso) {
}
