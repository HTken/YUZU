package com.yuzu.backend.plataforma;

import java.util.List;

import com.yuzu.backend.catalogo.CopiaCartaDto;

/**
 * El restaurante (o sucursal) recién creado. En una sucursal: lo que se copió de la carta (o null) y los
 * administradores de la principal que ya pueden entrar con su misma cuenta (el dueño).
 */
public record RestauranteCreadoDto(RestauranteResumenDto restaurante, CopiaCartaDto copia, List<String> duenos) {
}
