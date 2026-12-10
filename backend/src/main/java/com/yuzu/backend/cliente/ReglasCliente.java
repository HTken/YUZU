package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas de los datos de un cliente y de los ajustes de puntos, sin base de datos para poder probarlas solas. */
final class ReglasCliente {

    static final int NOMBRE_MAXIMO = 120;
    static final int CORREO_MAXIMO = 150;
    static final int NOTAS_MAXIMO = 300;
    static final int MOTIVO_MINIMO = 3;
    static final int MOTIVO_MAXIMO = 200;
    /** Más que esto en un solo ajuste es casi seguro un error al escribir. */
    static final int AJUSTE_MAXIMO = 100_000;

    private static final Pattern DNI = Pattern.compile("\\d{8}");
    private static final Pattern CELULAR = Pattern.compile("9\\d{8}");
    private static final Pattern CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private ReglasCliente() {
    }

    /** El DNI peruano: exactamente 8 números (se quitan los espacios). */
    static String dni(String texto) {
        String limpio = texto == null ? "" : texto.replaceAll("\\s+", "");
        if (!DNI.matcher(limpio).matches()) {
            throw malo("El DNI debe tener 8 números");
        }
        return limpio;
    }

    static String nombre(String texto) {
        String limpio = limpiar(texto);
        if (limpio == null || limpio.length() < 2) {
            throw malo("Escribe el nombre del cliente");
        }
        if (limpio.length() > NOMBRE_MAXIMO) {
            throw malo("El nombre no puede pasar de " + NOMBRE_MAXIMO + " caracteres");
        }
        return limpio;
    }

    /** Opcional. 9 números que empiezan con 9 (se quitan espacios y guiones, y el +51 si lo pusieron). */
    static String celular(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.replaceAll("[\\s-]+", "");
        if (limpio.startsWith("+51")) {
            limpio = limpio.substring(3);
        }
        if (!CELULAR.matcher(limpio).matches()) {
            throw malo("El celular debe tener 9 números y empezar con 9");
        }
        return limpio;
    }

    static String correo(String texto) {
        String limpio = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
        if (limpio.isEmpty()) {
            return null;
        }
        if (limpio.length() > CORREO_MAXIMO || !CORREO.matcher(limpio).matches()) {
            throw malo("El correo no es válido. Revísalo o déjalo vacío.");
        }
        return limpio;
    }

    /** Opcional. No puede ser una fecha futura ni de antes de 1900. */
    static LocalDate cumpleanos(LocalDate fecha, LocalDate hoy) {
        if (fecha == null) {
            return null;
        }
        if (fecha.isAfter(hoy) || fecha.getYear() < 1900) {
            throw malo("La fecha de cumpleaños no es válida");
        }
        return fecha;
    }

    static String notas(String texto) {
        String limpio = limpiar(texto);
        if (limpio != null && limpio.length() > NOTAS_MAXIMO) {
            throw malo("Las notas no pueden pasar de " + NOTAS_MAXIMO + " caracteres");
        }
        return limpio;
    }

    /**
     * Un ajuste de puntos a mano (solo el administrador): suma o resta, con motivo, y sin dejar el saldo en negativo.
     * Devuelve el motivo limpio.
     */
    static String ajuste(Integer puntos, int saldo, String motivo) {
        if (puntos == null || puntos == 0) {
            throw malo("Escribe cuántos puntos sumar (por ejemplo 50) o quitar (por ejemplo -50)");
        }
        if (Math.abs(puntos) > AJUSTE_MAXIMO) {
            throw malo("El ajuste no puede pasar de " + AJUSTE_MAXIMO + " puntos");
        }
        if (saldo + puntos < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El cliente tiene " + saldo + " puntos; no se le pueden quitar " + Math.abs(puntos));
        }
        String limpio = limpiar(motivo);
        if (limpio == null || limpio.length() < MOTIVO_MINIMO) {
            throw malo("Escribe el motivo del ajuste (al menos " + MOTIVO_MINIMO + " letras)");
        }
        if (limpio.length() > MOTIVO_MAXIMO) {
            throw malo("El motivo no puede pasar de " + MOTIVO_MAXIMO + " caracteres");
        }
        return limpio;
    }

    /** Cuántos soles para ganar 1 punto: de S/ 0.10 a S/ 10 000. */
    static BigDecimal solesPorPunto(BigDecimal valor) {
        if (valor == null || valor.compareTo(new BigDecimal("0.10")) < 0 || valor.compareTo(new BigDecimal("10000")) > 0) {
            throw malo("Los soles por punto deben ir de 0.10 a 10000");
        }
        return valor;
    }

    /** Cuánto vale 1 punto al canjearlo: de S/ 0.01 a S/ 1 000. */
    static BigDecimal valorPunto(BigDecimal valor) {
        if (valor == null || valor.compareTo(new BigDecimal("0.01")) < 0 || valor.compareTo(new BigDecimal("1000")) > 0) {
            throw malo("El valor de cada punto debe ir de 0.01 a 1000");
        }
        return valor;
    }

    private static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
