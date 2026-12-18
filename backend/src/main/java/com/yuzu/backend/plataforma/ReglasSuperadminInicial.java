package com.yuzu.backend.plataforma;

import java.util.regex.Pattern;

/**
 * Decide si al arrancar hay que crear el primer administrador de la consola (SUPERADMIN) con los datos del archivo
 * {@code .env} del servidor ({@code YUZU_SUPERADMIN_USUARIO}, {@code YUZU_SUPERADMIN_CLAVE} y, opcional,
 * {@code YUZU_SUPERADMIN_NOMBRE}). Solo se crea si la consola todavía no tiene ningún administrador: después esos datos
 * se ignoran (no cambian la contraseña ni crean otro). Sin Spring ni base de datos, para poder probarla sola.
 */
public final class ReglasSuperadminInicial {

    static final int CLAVE_MINIMA = ReglasClaveSuperadmin.MINIMA;
    static final int CLAVE_MAXIMA = ReglasClaveSuperadmin.MAXIMA;
    static final String NOMBRE_POR_DEFECTO = "Administrador YUZU";

    private static final Pattern USUARIO_VALIDO = Pattern.compile("[a-zA-Z0-9._-]{3,60}");

    private ReglasSuperadminInicial() {
    }

    public enum Accion {
        /** Crear el administrador con {@link Decision#usuario()}, {@link Decision#nombre()} y la clave recibida. */
        CREAR,
        /** La consola ya tiene administradores: no se hace nada (lo normal, desde el segundo arranque). */
        YA_HAY_ADMINISTRADORES,
        /** No hay administradores y tampoco datos para crear el primero: nadie podrá entrar a la consola. */
        FALTAN_DATOS,
        /** Hay datos, pero no sirven: {@link Decision#mensaje()} dice qué corregir en el .env. */
        DATOS_INVALIDOS
    }

    /** {@code usuario} y {@code nombre} ya limpios (solo cuando la acción es CREAR); {@code mensaje} para el log. */
    public record Decision(Accion accion, String usuario, String nombre, String mensaje) {
    }

    public static Decision decidir(boolean hayAdministradores, String usuario, String clave, String nombre) {
        if (hayAdministradores) {
            return new Decision(Accion.YA_HAY_ADMINISTRADORES, null, null, null);
        }
        String u = usuario == null ? "" : usuario.trim();
        String c = clave == null ? "" : clave;
        if (u.isEmpty() && c.isEmpty()) {
            return invalida(Accion.FALTAN_DATOS, "La consola de YUZU no tiene ningún administrador y nadie podrá entrar a"
                    + " ella. Escribe YUZU_SUPERADMIN_USUARIO y YUZU_SUPERADMIN_CLAVE en el archivo .env del servidor y"
                    + " reinicia el backend (docker compose up -d).");
        }
        if (u.isEmpty()) {
            return invalida(Accion.DATOS_INVALIDOS, "Falta YUZU_SUPERADMIN_USUARIO en el archivo .env (la clave sí está)."
                    + " Escríbelo y reinicia el backend.");
        }
        if (c.isEmpty()) {
            return invalida(Accion.DATOS_INVALIDOS, "Falta YUZU_SUPERADMIN_CLAVE en el archivo .env (el usuario sí está)."
                    + " Escríbela y reinicia el backend.");
        }
        if (!USUARIO_VALIDO.matcher(u).matches()) {
            return invalida(Accion.DATOS_INVALIDOS, "YUZU_SUPERADMIN_USUARIO debe tener entre 3 y 60 caracteres, solo"
                    + " letras sin tildes, números, punto, guion o guion bajo (sin espacios). Corrígelo en el .env y"
                    + " reinicia el backend.");
        }
        if (c.length() < CLAVE_MINIMA || c.length() > CLAVE_MAXIMA) {
            return invalida(Accion.DATOS_INVALIDOS, "YUZU_SUPERADMIN_CLAVE debe tener entre " + CLAVE_MINIMA + " y "
                    + CLAVE_MAXIMA + " caracteres (es la cuenta que maneja todos los restaurantes). Corrígela en el .env"
                    + " y reinicia el backend.");
        }
        if (!c.strip().equals(c)) {
            return invalida(Accion.DATOS_INVALIDOS, "YUZU_SUPERADMIN_CLAVE empieza o termina con un espacio (a veces se"
                    + " cuela al copiar y pegar). Quítalo en el .env y reinicia el backend.");
        }
        if (c.toLowerCase().contains(u.toLowerCase())) {
            return invalida(Accion.DATOS_INVALIDOS, "YUZU_SUPERADMIN_CLAVE no puede contener el usuario. Elige otra en el"
                    + " .env y reinicia el backend.");
        }
        String n = nombre == null || nombre.isBlank() ? NOMBRE_POR_DEFECTO : nombre.trim();
        if (n.length() > 150) {
            return invalida(Accion.DATOS_INVALIDOS, "YUZU_SUPERADMIN_NOMBRE puede tener hasta 150 caracteres. Acórtalo en"
                    + " el .env y reinicia el backend.");
        }
        return new Decision(Accion.CREAR, u, n, null);
    }

    private static Decision invalida(Accion accion, String mensaje) {
        return new Decision(accion, null, null, mensaje);
    }
}
