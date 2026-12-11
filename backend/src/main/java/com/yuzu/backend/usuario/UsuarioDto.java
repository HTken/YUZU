package com.yuzu.backend.usuario;

/**
 * Lo que se envía al navegador. Nunca incluye la clave, ni siquiera cifrada. todasLasSucursales: si este administrador
 * entra con su cuenta a todas las sucursales del grupo (Mejora 12).
 */
public record UsuarioDto(
        Long id,
        String usuario,
        String nombre,
        String email,
        String rol,
        boolean activo,
        boolean todasLasSucursales) {

    public static UsuarioDto desde(Usuario u) {
        return new UsuarioDto(u.getId(), u.getUsuario(), u.getNombre(), u.getEmail(), u.getRol(), u.isActivo(),
                u.isTodasLasSucursales());
    }
}
