package com.yuzu.backend.soporte;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

/** Las reglas del acceso de soporte, sin base de datos, para poder probarlas solas. */
public final class ReglasSoporte {

    /** El nombre de la cuenta de soporte. La "@" no se admite en un usuario normal, así que nunca choca con uno. */
    public static final String USUARIO = "soporte@yuzu";
    public static final String NOMBRE = "Soporte YUZU";

    /** Cuánto sirve el código con el que se abre la página del cliente. */
    static final int MINUTOS_CODIGO = 2;

    private static final SecureRandom AZAR = new SecureRandom();

    private ReglasSoporte() {
    }

    /** Un código imposible de adivinar (256 bits), apto para ir en una dirección web. */
    static String nuevoCodigo() {
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Lo que se guarda del código: su huella SHA-256 (con la base de datos no se puede usar). */
    static String huella(String codigo) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sirve solo una vez y antes de vencer. */
    static boolean sirve(LocalDateTime venceEn, LocalDateTime entradoEn, LocalDateTime ahora) {
        return entradoEn == null && ahora.isBefore(venceEn);
    }
}
