package com.yuzu.backend.pedido;

/**
 * Desde dónde salen los delivery (la dirección del local, de "Datos del negocio") y la clave de Google Maps para ver el
 * mapa dentro de YUZU (es una clave para el navegador; vacía si no se configuró).
 */
public record OrigenDto(String direccion, String claveMapa) {
}
