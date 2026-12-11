package com.yuzu.backend.mesa;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * El código del QR de cada mesa: 20 letras minúsculas y números al azar (más de 100 bits), imposible de adivinar o de
 * recorrer uno por uno. Va en el enlace de la carta, así que solo quien escanea el QR de esa mesa llama desde ella.
 */
public final class CodigosQr {

    static final int LARGO = 20;
    private static final String LETRAS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final Pattern FORMATO = Pattern.compile("[a-z0-9]{" + LARGO + "}");
    private static final SecureRandom AZAR = new SecureRandom();

    private CodigosQr() {
    }

    public static String nuevo() {
        StringBuilder codigo = new StringBuilder(LARGO);
        for (int i = 0; i < LARGO; i++) {
            codigo.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
        }
        return codigo.toString();
    }

    /** Si el texto tiene la forma de un código (antes de buscarlo en la base). */
    public static boolean valido(String texto) {
        return texto != null && FORMATO.matcher(texto).matches();
    }
}
