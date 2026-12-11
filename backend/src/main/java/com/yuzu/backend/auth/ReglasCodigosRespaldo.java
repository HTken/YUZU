package com.yuzu.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Códigos de respaldo de la verificación en dos pasos: 10 códigos de un solo uso, como "K7MP-X9QR", para entrar si
 * se pierde el celular. Sin letras que se confunden al copiarlos a mano (ni 0/O ni 1/I). Lógica pura, sin Spring.
 */
public final class ReglasCodigosRespaldo {

    public static final int CANTIDAD = 10;

    /** 32 caracteres: cada uno sale de 5 bits al azar, sin que ninguno salga más que otro. */
    static final String ALFABETO = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int LARGO = 8;

    private ReglasCodigosRespaldo() {
    }

    /** Diez códigos nuevos, distintos entre sí, como "K7MP-X9QR" (así se muestran y se imprimen). */
    public static List<String> generar(Random aleatorio) {
        Set<String> codigos = new LinkedHashSet<>();
        while (codigos.size() < CANTIDAD) {
            StringBuilder codigo = new StringBuilder(LARGO + 1);
            for (int i = 0; i < LARGO; i++) {
                if (i == LARGO / 2) {
                    codigo.append('-');
                }
                codigo.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
            }
            codigos.add(codigo.toString());
        }
        return new ArrayList<>(codigos);
    }

    /**
     * Lo que escribió la persona, listo para comparar: sin espacios ni guiones y en mayúsculas ("k7mp x9qr" →
     * "K7MPX9QR"). Si no tiene la forma de un código de respaldo (por ejemplo, un código de 6 números de la app),
     * devuelve null.
     */
    public static String normalizar(String escrito) {
        if (escrito == null) {
            return null;
        }
        String limpio = escrito.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (limpio.length() != LARGO) {
            return null;
        }
        for (int i = 0; i < limpio.length(); i++) {
            if (ALFABETO.indexOf(limpio.charAt(i)) < 0) {
                return null;
            }
        }
        return limpio;
    }

    /** La huella que se guarda en la base (SHA-256 en hexadecimal): el código en sí nunca se guarda. */
    public static String huella(String normalizado) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(normalizado.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java sin SHA-256", e);
        }
    }
}
