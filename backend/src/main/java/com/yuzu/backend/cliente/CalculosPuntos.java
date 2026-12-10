package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las cuentas de los puntos, sin base de datos para poder probarlas solas.
 *
 * Se ganan por lo que se paga (sin la propina y sin lo que se pagó con puntos): 1 punto por cada "solesPorPunto"
 * completos. Se canjean como descuento al cobrar: cada punto vale "valorPunto" soles, sin pasar del total.
 */
public final class CalculosPuntos {

    private CalculosPuntos() {
    }

    /** Los puntos que da un pago. Solo cuentan los tramos completos: S/ 59.90 con S/ 10 por punto son 5 puntos. */
    public static int ganados(BigDecimal pagado, BigDecimal solesPorPunto) {
        if (pagado == null || solesPorPunto == null || pagado.signum() <= 0 || solesPorPunto.signum() <= 0) {
            return 0;
        }
        return pagado.divide(solesPorPunto, 0, RoundingMode.DOWN).intValueExact();
    }

    /** Cuántos soles de descuento son esos puntos. */
    public static BigDecimal montoCanje(int puntos, BigDecimal valorPunto) {
        if (puntos <= 0 || valorPunto == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        return valorPunto.multiply(BigDecimal.valueOf(puntos)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Lo más que se puede canjear: lo que tiene el cliente, sin que el descuento pase del total. */
    public static int maximoCanjeable(int saldo, BigDecimal valorPunto, BigDecimal total) {
        if (saldo <= 0 || valorPunto == null || valorPunto.signum() <= 0 || total == null || total.signum() <= 0) {
            return 0;
        }
        int porTotal = total.divide(valorPunto, 0, RoundingMode.DOWN).intValueExact();
        return Math.min(saldo, porTotal);
    }

    /**
     * Revisa un canje y devuelve cuánto descuenta. Sin canje (0 o nada) descuenta 0. El programa tiene que estar
     * activo, el cliente tener esos puntos y el descuento no pasar del total de la cuenta.
     */
    public static BigDecimal canje(Integer puntos, Integer saldo, boolean programaActivo, BigDecimal valorPunto,
                                   BigDecimal total) {
        if (puntos == null || puntos == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (puntos < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Los puntos a canjear no pueden ser negativos");
        }
        if (saldo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige al cliente para canjear sus puntos");
        }
        if (!programaActivo) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El programa de puntos está apagado. Actívalo en Configuración > Puntos para canjear.");
        }
        if (puntos > saldo) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El cliente tiene " + Math.max(saldo, 0) + " puntos; no puede canjear " + puntos);
        }
        BigDecimal monto = montoCanje(puntos, valorPunto);
        if (monto.compareTo(total) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Con " + puntos + " puntos el descuento (S/ " + monto.toPlainString() + ") pasa del total (S/ "
                            + total.setScale(2, RoundingMode.HALF_UP).toPlainString() + "). Usa como máximo "
                            + maximoCanjeable(saldo, valorPunto, total) + " puntos.");
        }
        return monto;
    }
}
