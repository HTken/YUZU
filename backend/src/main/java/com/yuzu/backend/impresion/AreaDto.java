package com.yuzu.backend.impresion;

/** Un área de preparación. id 0 es la Cocina (siempre está). categorias: cuántas categorías se preparan ahí. */
public record AreaDto(long id, String nombre, boolean activo, int categorias) {
}
