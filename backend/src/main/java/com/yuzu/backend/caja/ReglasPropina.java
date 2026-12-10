package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas de la propina, sin base de datos para poder probarlas solas.
 *
 * La propina va aparte de la venta: no suma en el total cobrado ni en los informes de ventas, pero sí en la caja.
 * Si se dejó en efectivo, ese dinero está en el cajón (y sale de él si se anula la venta).
 */
final class ReglasPropina {

    private ReglasPropina() {
    }

    /** Una propina ya revisada. Sin propina: monto 0 y método null. */
    record Propina(BigDecimal monto, String metodo) {

        static final Propina NINGUNA = new Propina(BigDecimal.ZERO.setScale(2), null);

        /** Lo que de esta propina entró al cajón. */
        BigDecimal efectivo() {
            return PagoPedido.EFECTIVO.equals(metodo) ? monto : BigDecimal.ZERO;
        }
    }

    /**
     * Revisa la propina. "tope" es el consumo de la mesa sin descuentos: una propina mayor es casi seguro un error
     * al escribir (por ejemplo 500 en vez de 5.00), así que no se acepta.
     */
    static Propina validar(BigDecimal monto, String metodo, BigDecimal tope) {
        if (monto == null || monto.signum() == 0) {
            return Propina.NINGUNA;
        }
        if (monto.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La propina no puede ser negativa");
        }
        if (monto.stripTrailingZeros().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La propina puede tener hasta 2 decimales");
        }
        if (monto.compareTo(tope) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La propina (S/ " + soles(monto) + ") no puede pasar del consumo de la mesa (S/ " + soles(tope)
                            + "). Revisa el monto.");
        }
        String limpio = metodo == null ? "" : metodo.trim().toUpperCase(Locale.ROOT);
        if (limpio.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica con qué se paga la propina");
        }
        if (!CajaService.METODOS.contains(limpio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El método de pago de la propina no es válido");
        }
        return new Propina(monto.setScale(2, RoundingMode.HALF_UP), limpio);
    }

    private static String soles(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
