package com.yuzu.backend.carta;

/**
 * Un aviso pendiente para el personal: "Mesa 3 llama al mozo". Fechas en UTC. {@code mozo}: quien atiende la cuenta
 * abierta de esa mesa, si tiene una (null si está libre).
 */
public record LlamadaDto(Long id, Long mesaId, String mesa, String tipo, String texto, String creadaEn,
                         String ultimoAvisoEn, String mozo) {
}
