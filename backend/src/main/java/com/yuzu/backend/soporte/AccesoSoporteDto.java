package com.yuzu.backend.soporte;

/** Una línea del historial de soporte de la consola. */
public record AccesoSoporteDto(Long id, String restaurante, String subdominio, String administrador, String entradoEn) {
}
