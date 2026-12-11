package com.yuzu.backend.carta;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas de "Llamar al mozo" y "Pedir la cuenta" desde la carta de una mesa, sin base de datos para poder probarlas
 * solas. Como cualquiera con el QR puede tocar el botón, se cuida que no se pueda llenar de avisos al personal.
 */
final class ReglasCarta {

    static final String MOZO = "MOZO";
    static final String CUENTA = "CUENTA";

    /** Un aviso sin atender más viejo que esto ya no se muestra (alguien atendió la mesa sin tocar "Voy"). */
    static final Duration VIGENCIA = Duration.ofMinutes(30);
    /** Si el comensal vuelve a tocar el botón antes de esto, no se avisa de nuevo. */
    static final Duration REPETIR_DESPUES = Duration.ofMinutes(2);
    /** Como mucho, estos avisos nuevos por mesa en una hora. */
    static final int MAXIMO_POR_HORA = 12;

    /** NUEVA: se crea el aviso. RECORDAR: ya había uno sin atender hace rato, se avisa otra vez. YA_AVISADO: hace nada. */
    enum Decision { NUEVA, RECORDAR, YA_AVISADO, DEMASIADAS }

    private ReglasCarta() {
    }

    static String tipo(String texto) {
        String tipo = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        if (!MOZO.equals(tipo) && !CUENTA.equals(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ese aviso no existe");
        }
        return tipo;
    }

    /** Si un aviso sin atender todavía se muestra. */
    static boolean vigente(LocalDateTime creada, LocalDateTime ahora) {
        return !ahora.isAfter(creada.plus(VIGENCIA));
    }

    /**
     * @param ultimoAvisoPendiente cuándo se avisó por última vez una llamada del mismo tipo de esa mesa que sigue sin
     *                             atender y vigente; null si no hay ninguna
     * @param nuevasUltimaHora     cuántas llamadas se crearon en esa mesa en la última hora
     */
    static Decision decidir(LocalDateTime ultimoAvisoPendiente, long nuevasUltimaHora, LocalDateTime ahora) {
        if (ultimoAvisoPendiente != null) {
            return ahora.isBefore(ultimoAvisoPendiente.plus(REPETIR_DESPUES)) ? Decision.YA_AVISADO : Decision.RECORDAR;
        }
        return nuevasUltimaHora >= MAXIMO_POR_HORA ? Decision.DEMASIADAS : Decision.NUEVA;
    }

    /** Lo que ve el comensal después de tocar el botón. */
    static String respuesta(String tipo, Decision decision) {
        return switch (decision) {
            case NUEVA, RECORDAR -> CUENTA.equals(tipo)
                    ? "Listo, ya pedimos tu cuenta. En un momento te la traen."
                    : "Listo, ya avisamos al personal. En un momento te atienden.";
            case YA_AVISADO -> "Ya avisamos hace un momento. En breve te atienden.";
            case DEMASIADAS -> throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Ya avisamos varias veces desde esta mesa. Si nadie viene, haz una seña al personal.");
        };
    }

    /** Lo que ve el personal: "Mesa 3 llama al mozo", "Mesa 3 pide la cuenta". */
    static String texto(String tipo, String mesa) {
        return mesa + (CUENTA.equals(tipo) ? " pide la cuenta" : " llama al mozo");
    }
}
