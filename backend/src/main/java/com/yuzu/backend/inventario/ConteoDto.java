package com.yuzu.backend.inventario;

/** Cuántos insumos se contaron y en cuántos había diferencia (esos se ajustaron). */
public record ConteoDto(int contados, int ajustados) {
}
