package com.yuzu.backend.auth;

/**
 * La sesión recién creada. {@code sucursales}: a cuántas sucursales puede entrar este usuario (1 si no es el dueño de
 * un grupo); con más de una, la pantalla muestra el selector de sucursal.
 */
public record LoginResponse(
        String token,
        long expiraEnSegundos,
        String usuario,
        String nombre,
        String rol,
        String restaurante,
        String subdominio,
        int sucursales,
        boolean soporte) {

    public SesionDto sesion() {
        return new SesionDto(expiraEnSegundos, usuario, nombre, rol, restaurante, subdominio, sucursales, soporte);
    }
}
