package com.yuzu.backend.plataforma;

/**
 * Reglas de la contraseña de un administrador de la consola (SUPERADMIN): qué contraseña nueva se acepta y si una
 * sesión sigue sirviendo después de un cambio. Sin Spring ni base de datos, para poder probarla sola.
 */
public final class ReglasClaveSuperadmin {

    /** Más larga que la del personal de un restaurante (8): es la cuenta que maneja todos los restaurantes. */
    public static final int MINIMA = 12;
    /** BCrypt solo mira los primeros 72 bytes; 64 caracteres deja margen para letras con tilde. */
    public static final int MAXIMA = 64;

    private ReglasClaveSuperadmin() {
    }

    /**
     * Qué tiene de malo la contraseña nueva, en palabras para la pantalla, o {@code null} si sirve. Que sea distinta de
     * la actual se revisa aparte (hace falta la huella guardada).
     */
    public static String problemaClaveNueva(String usuario, String nueva) {
        if (nueva == null || nueva.isEmpty()) {
            return "Escribe la contraseña nueva.";
        }
        if (nueva.length() < MINIMA || nueva.length() > MAXIMA) {
            return "La contraseña nueva debe tener entre " + MINIMA + " y " + MAXIMA + " caracteres.";
        }
        if (!nueva.strip().equals(nueva)) {
            return "La contraseña nueva no puede empezar ni terminar con un espacio.";
        }
        if (usuario != null && !usuario.isBlank() && nueva.toLowerCase().contains(usuario.trim().toLowerCase())) {
            return "La contraseña nueva no puede contener tu usuario.";
        }
        return null;
    }

    /**
     * Si una sesión de la consola sigue sirviendo: el token lleva la versión de la contraseña con que se emitió
     * ({@code cv}) y tiene que ser la de ahora. Los tokens de antes de esta regla no la traen y cuentan como versión 0,
     * así que siguen sirviendo mientras la contraseña no se cambie.
     */
    public static boolean sesionVigente(Number versionDelToken, int versionActual) {
        int version = versionDelToken == null ? 0 : versionDelToken.intValue();
        return version == versionActual;
    }

    /** La versión que sigue después de cambiar la contraseña. */
    public static int siguienteVersion(int versionActual) {
        return versionActual + 1;
    }
}
