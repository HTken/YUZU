package com.yuzu.backend.opciones;

import java.util.List;

/** Un grupo con sus opciones y los platos donde se ofrece. */
public record GrupoDto(Long id, String nombre, int minimo, int maximo, List<OpcionDto> opciones,
                       List<Long> productoIds) {
}
