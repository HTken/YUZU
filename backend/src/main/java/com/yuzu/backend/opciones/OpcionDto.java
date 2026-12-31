package com.yuzu.backend.opciones;

import java.math.BigDecimal;

public record OpcionDto(Long id, String nombre, BigDecimal precio, boolean activo) {
}
