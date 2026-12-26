package com.yuzu.backend.auth;

/**
 * Lo que ve el navegador después de iniciar sesión: el token en sí va solo en la cookie httpOnly. {@code subdominio}:
 * la sucursal de esta sesión; {@code sucursales}: a cuántas puede entrar (más de 1 = es el dueño de un grupo).
 */
public record SesionDto(
        long expiraEnSegundos,
        String usuario,
        String nombre,
        String rol,
        String restaurante,
        String subdominio,
        int sucursales,
        /** true = es una sesión de soporte de YUZU (la pantalla lo avisa). */
        boolean soporte) {
}
