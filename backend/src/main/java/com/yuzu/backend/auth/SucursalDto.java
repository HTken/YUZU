package com.yuzu.backend.auth;

/**
 * Una sucursal a la que puede entrar el usuario (Mejora 12). {@code actual}: la de esta sesión; {@code principal}: la
 * sucursal principal del grupo. {@code venceEn} en AAAA-MM-DD.
 */
public record SucursalDto(
        Long id,
        String nombre,
        String subdominio,
        String estado,
        String plan,
        String venceEn,
        boolean actual,
        boolean principal) {
}
