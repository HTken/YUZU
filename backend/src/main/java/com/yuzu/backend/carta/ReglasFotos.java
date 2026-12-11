package com.yuzu.backend.carta;

import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas de las fotos de los platos (tamaños), sin base de datos ni imágenes para poder probarlas solas. */
final class ReglasFotos {

    /** El lado más largo de la foto guardada: suficiente para verse bien en un celular y que cargue rápido. */
    static final int LADO_MAXIMO = 900;
    static final long BYTES_MAXIMOS = 8L * 1024 * 1024;
    /** Más que esto (por ejemplo, una imagen de 10 000 × 10 000) no se abre: podría dejar sin memoria al servidor. */
    static final long PIXELES_MAXIMOS = 50_000_000L;

    private static final Pattern CLAVE = Pattern.compile("[a-f0-9]{32}");

    private ReglasFotos() {
    }

    /** El ancho y alto finales: el lado más largo queda en {@code maximo} (si era más grande) sin deformar la foto. */
    static int[] medidas(int ancho, int alto, int maximo) {
        int lado = Math.max(ancho, alto);
        if (lado <= maximo) {
            return new int[] {ancho, alto};
        }
        double escala = (double) maximo / lado;
        return new int[] {Math.max(1, (int) Math.round(ancho * escala)), Math.max(1, (int) Math.round(alto * escala))};
    }

    /**
     * Para fotos muy grandes, se lee solo 1 de cada N píxeles (sin perder calidad visible): así una foto de 12 MP del
     * celular no ocupa cientos de MB de memoria al achicarla. Siempre queda al menos el doble de lo necesario.
     */
    static int submuestreo(int ancho, int alto, int maximo) {
        return Math.max(1, Math.max(ancho, alto) / (maximo * 2));
    }

    static void exigirPeso(long bytes) {
        if (bytes <= 0) {
            throw malo("Elige una foto");
        }
        if (bytes > BYTES_MAXIMOS) {
            throw malo("La foto pesa demasiado (máximo 8 MB). Prueba con otra o tómala con menos resolución.");
        }
    }

    static void exigirPixeles(int ancho, int alto) {
        if (ancho <= 0 || alto <= 0) {
            throw noEsFoto();
        }
        if ((long) ancho * alto > PIXELES_MAXIMOS) {
            throw malo("La foto es demasiado grande (más de 50 megapíxeles). Prueba con otra.");
        }
    }

    static boolean claveValida(String clave) {
        return clave != null && CLAVE.matcher(clave).matches();
    }

    static ResponseStatusException noEsFoto() {
        return malo("Ese archivo no es una foto que se pueda usar. Sube una foto JPG o PNG.");
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
