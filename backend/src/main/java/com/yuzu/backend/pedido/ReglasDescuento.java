package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas para dar un descuento (a un plato o a toda la cuenta), sin base de datos para poder probarlas solas.
 * Quién puede darlo (solo el administrador) lo decide SecurityConfig.
 */
final class ReglasDescuento {

    static final int MOTIVO_MAXIMO = 120;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private ReglasDescuento() {
    }

    /** Un descuento ya revisado: el tipo en mayúsculas, el valor y el motivo limpio (o null si no se escribió). */
    record Descuento(String tipo, BigDecimal valor, String motivo) {
    }

    /**
     * Revisa el descuento que se quiere dar sobre esa base (el importe del plato, o lo que queda de la cuenta después
     * de los descuentos de cada plato). Un porcentaje va de 0.01 a 100; un monto no puede pasar de la base.
     */
    static Descuento validar(String tipo, BigDecimal valor, String motivo, BigDecimal base) {
        String limpio = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!CalculosPedido.PORCENTAJE.equals(limpio) && !CalculosPedido.MONTO.equals(limpio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Elige si el descuento es en porcentaje o en soles");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe un descuento mayor a 0");
        }
        if (valor.stripTrailingZeros().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El descuento puede tener hasta 2 decimales");
        }
        if (base == null || base.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No queda nada que descontar");
        }
        if (CalculosPedido.PORCENTAJE.equals(limpio) && valor.compareTo(CIEN) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El porcentaje no puede pasar de 100 %");
        }
        if (CalculosPedido.MONTO.equals(limpio) && valor.compareTo(base) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El descuento (S/ " + soles(valor) + ") no puede ser mayor que el importe (S/ " + soles(base) + ")");
        }
        return new Descuento(limpio, valor, motivo(motivo));
    }

    /** El motivo sin espacios de más; null si no se escribió. Es opcional, pero queda como constancia si se pone. */
    static String motivo(String texto) {
        String limpio = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            return null;
        }
        if (limpio.length() > MOTIVO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El motivo del descuento no puede pasar de " + MOTIVO_MAXIMO + " caracteres");
        }
        return limpio;
    }

    private static String soles(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
