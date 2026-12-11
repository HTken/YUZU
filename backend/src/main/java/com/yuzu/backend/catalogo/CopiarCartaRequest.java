package com.yuzu.backend.catalogo;

import jakarta.validation.constraints.NotNull;

/** De qué sucursal copiar la carta y si copiar también sus insumos (sin stock) y las recetas. */
public record CopiarCartaRequest(
        @NotNull(message = "Elige de qué sucursal copiar la carta")
        Long desdeRestauranteId,
        boolean insumosYRecetas) {
}
