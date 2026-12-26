package com.yuzu.backend.soporte;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EntrarSoporteRequest(@NotBlank @Size(max = 100) String codigo) {
}
