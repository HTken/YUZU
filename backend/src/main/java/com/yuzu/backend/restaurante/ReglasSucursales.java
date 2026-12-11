package com.yuzu.backend.restaurante;

import java.util.regex.Pattern;

/**
 * Reglas de las sucursales (Mejora 12), sin base de datos. Un grupo es la sucursal principal y las que apuntan a ella
 * con {@code sucursal_de}. Los clientes frecuentes y el programa de puntos del grupo se guardan con el id de la
 * principal.
 */
public final class ReglasSucursales {

    /** La cookie de sesión de cada sucursal: así dos sucursales abiertas en dos pestañas no se pisan la sesión. */
    public static final String PREFIJO_COOKIE = "yuzu_token_";

    /** El encabezado con que el navegador dice en qué sucursal está (su subdominio). */
    public static final String ENCABEZADO = "X-Yuzu-Sucursal";

    /** Lo mismo, para la conexión en vivo (el navegador no deja poner encabezados en ella). */
    public static final String PARAMETRO = "sucursal";

    private static final Pattern SUBDOMINIO = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");

    private ReglasSucursales() {
    }

    /** El id de la principal del grupo (el propio, si el restaurante no es sucursal de nadie). */
    public static Long principal(Long id, Long sucursalDe) {
        return sucursalDe != null ? sucursalDe : id;
    }

    /** Si el texto es un subdominio posible (minúsculas, números y guiones, sin empezar ni terminar en guion). */
    public static boolean subdominioValido(String texto) {
        return texto != null && SUBDOMINIO.matcher(texto).matches();
    }

    /** El nombre de la cookie de sesión de esa sucursal, o null si no es un subdominio válido. */
    public static String cookieDe(String subdominio) {
        String limpio = subdominio == null ? null : subdominio.trim().toLowerCase();
        return subdominioValido(limpio) ? PREFIJO_COOKIE + limpio : null;
    }

    /**
     * Si un usuario puede entrar a un restaurante: al suyo, si está activo; a otro, solo si es un administrador activo
     * con la marca "todas las sucursales" y los dos son del mismo grupo.
     */
    public static boolean puedeEntrar(boolean activo, String rol, boolean todasLasSucursales, Long restauranteUsuario,
                                      Long grupoUsuario, Long restauranteDestino, Long grupoDestino) {
        if (!activo) {
            return false;
        }
        if (restauranteUsuario.equals(restauranteDestino)) {
            return true;
        }
        return "ADMIN".equals(rol) && todasLasSucursales && grupoUsuario.equals(grupoDestino);
    }
}
