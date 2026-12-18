package com.yuzu.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Los códigos de 6 números que llegan por correo: para recuperar la contraseña olvidada y para confirmar que un correo
 * es de quien lo puso. Más la contraseña nueva que se acepta y los textos de los correos. Sin Spring ni base de datos,
 * para poder probarla sola.
 */
public final class ReglasCodigosCorreo {

    public static final int MINUTOS_VALIDEZ = 15;
    public static final int MAX_INTENTOS = 5;
    /** Cuántos códigos se mandan como mucho, por persona y para lo mismo, en una hora. */
    public static final int MAX_POR_HORA = 3;
    /** Los mismos límites de siempre para la contraseña del personal (UsuarioCrearRequest). */
    public static final int CLAVE_MINIMA = 8;
    public static final int CLAVE_MAXIMA = 64;

    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");

    private ReglasCodigosCorreo() {
    }

    public enum Proposito {
        RECUPERAR_CLAVE,
        CONFIRMAR_CORREO
    }

    public enum Estado {
        VIGENTE,
        VENCIDO,
        USADO,
        AGOTADO
    }

    /** Un código nuevo: 6 números (puede empezar con 0). */
    public static String generar(RandomGenerator azar) {
        return String.format("%06d", azar.nextInt(1_000_000));
    }

    /** Lo que escribió la persona, sin espacios ni guiones; null si no son 6 números. */
    public static String normalizar(String escrito) {
        if (escrito == null) {
            return null;
        }
        String limpio = escrito.replaceAll("[\\s-]", "");
        return limpio.matches("\\d{6}") ? limpio : null;
    }

    /**
     * La huella que se guarda en vez del código: HMAC-SHA256 con el secreto del servidor, ligada a la persona y a para
     * qué es. Aunque alguien leyera la base, no podría sacar los códigos sin ese secreto.
     */
    public static String huella(String secreto, long usuarioId, Proposito proposito, String codigo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] firma = mac.doFinal((usuarioId + ":" + proposito.name() + ":" + codigo)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(firma);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular la huella del código", e);
        }
    }

    /** Compara dos huellas sin que el tiempo que tarda delate cuántos caracteres coinciden. */
    public static boolean coinciden(String a, String b) {
        return a != null && b != null && MessageDigest.isEqual(
                a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    public static Estado estado(LocalDateTime venceEn, LocalDateTime usadoEn, int intentos, LocalDateTime ahora) {
        if (usadoEn != null) {
            return Estado.USADO;
        }
        if (intentos >= MAX_INTENTOS) {
            return Estado.AGOTADO;
        }
        return ahora.isBefore(venceEn) ? Estado.VIGENTE : Estado.VENCIDO;
    }

    public static boolean puedeMandarOtro(long mandadosEnLaUltimaHora) {
        return mandadosEnLaUltimaHora < MAX_POR_HORA;
    }

    /** El correo limpio (sin espacios y en minúsculas) o null si no parece un correo. */
    public static String normalizarCorreo(String correo) {
        if (correo == null) {
            return null;
        }
        String limpio = correo.trim().toLowerCase(Locale.ROOT);
        return limpio.length() <= 150 && CORREO.matcher(limpio).matches() ? limpio : null;
    }

    /** "kenji@gmail.com" → "ke•••@gmail.com", para mostrar a dónde se mandó sin escribirlo entero. */
    public static String enmascarar(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba < 0) {
            return "•••";
        }
        String nombre = correo.substring(0, arroba);
        String inicio = nombre.length() <= 2 ? nombre.substring(0, 1) : nombre.substring(0, 2);
        return inicio + "•••" + correo.substring(arroba);
    }

    /** Qué tiene de malo la contraseña nueva, en palabras para la pantalla, o null si sirve. */
    public static String problemaClave(String usuario, String clave) {
        if (clave == null || clave.isEmpty()) {
            return "Escribe la contraseña nueva.";
        }
        if (clave.length() < CLAVE_MINIMA || clave.length() > CLAVE_MAXIMA) {
            return "La contraseña nueva debe tener entre " + CLAVE_MINIMA + " y " + CLAVE_MAXIMA + " caracteres.";
        }
        if (!clave.strip().equals(clave)) {
            return "La contraseña nueva no puede empezar ni terminar con un espacio.";
        }
        if (usuario != null && !usuario.isBlank()
                && clave.toLowerCase(Locale.ROOT).contains(usuario.trim().toLowerCase(Locale.ROOT))) {
            return "La contraseña nueva no puede contener tu usuario.";
        }
        return null;
    }

    // ---------- Los correos ----------

    public record Correo(String asunto, String cuerpo) {
    }

    public static Correo recuperarClave(String restaurante, String nombre, String usuario, String codigo) {
        return new Correo("Tu código para recuperar tu contraseña de YUZU: " + codigo,
                "Hola, " + nombre + ":\n\n"
                        + "Alguien pidió recuperar la contraseña de tu usuario «" + usuario + "» en " + restaurante
                        + ".\n\n"
                        + "Tu código es: " + codigo + "\n\n"
                        + "Escríbelo en YUZU para elegir tu contraseña nueva. Vence en " + MINUTOS_VALIDEZ
                        + " minutos y sirve una sola vez.\n\n"
                        + "Si no lo pediste tú, no hagas nada: tu contraseña no cambia. Nadie de YUZU te va a pedir "
                        + "este código.\n\n"
                        + "YUZU");
    }

    public static Correo confirmarCorreo(String restaurante, String nombre, String usuario, String codigo) {
        return new Correo("Confirma tu correo en YUZU: " + codigo,
                "Hola, " + nombre + ":\n\n"
                        + "Pusiste este correo en tu usuario «" + usuario + "» de " + restaurante
                        + " para poder recuperar tu contraseña si la olvidas.\n\n"
                        + "Tu código es: " + codigo + "\n\n"
                        + "Escríbelo en YUZU (Configuración > Seguridad) para confirmarlo. Vence en " + MINUTOS_VALIDEZ
                        + " minutos.\n\n"
                        + "Si no fuiste tú, ignora este correo: no se va a guardar.\n\n"
                        + "YUZU");
    }

    public static Correo claveCambiada(String restaurante, String nombre, String usuario, LocalDateTime cuandoUtc,
                                       boolean porRecuperacion) {
        String cuando = cuandoUtc.atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA).format(FECHA);
        return new Correo("Tu contraseña de YUZU cambió",
                "Hola, " + nombre + ":\n\n"
                        + "La contraseña de tu usuario «" + usuario + "» en " + restaurante + " cambió el " + cuando
                        + (porRecuperacion ? ", con un código que llegó a este correo" : "") + ".\n"
                        + "Por seguridad, se cerraron tus sesiones abiertas en otros equipos.\n\n"
                        + "Si no fuiste tú, avísale de inmediato al administrador de tu restaurante o al soporte de "
                        + "YUZU.\n\n"
                        + "YUZU");
    }
}
