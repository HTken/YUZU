package com.yuzu.backend.carta;

/** Un comensal llamó desde la carta: se avisa al personal recién cuando quedó guardado (ver AvisosDeLlamadas). */
public record LlamadaNueva(Long restauranteId, LlamadaDto llamada) {
}
