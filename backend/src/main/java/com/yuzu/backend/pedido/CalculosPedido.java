package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Las cuentas de una mesa: subtotal, descuentos y total, sin base de datos para poder probarlas solas.
 *
 * Un descuento se guarda como regla (PORCENTAJE o MONTO y su valor), nunca como monto ya calculado: así, si cambia
 * la cantidad de un plato o se anula, el descuento se vuelve a calcular solo y nunca queda desactualizado.
 *
 * El orden es siempre el mismo: primero el descuento de cada plato y después el de la cuenta, que se aplica sobre lo
 * que queda. Un descuento nunca deja nada en negativo: como mucho lo deja en 0 (una cortesía).
 */
public final class CalculosPedido {

    public static final String PORCENTAJE = "PORCENTAJE";
    public static final String MONTO = "MONTO";

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private CalculosPedido() {
    }

    /**
     * Las cuentas de un pedido. subtotal = lo pedido sin descuentos; total = lo que se cobra.
     * descuentoItems + descuentoCuenta = todo lo descontado.
     */
    public record Totales(BigDecimal subtotal, BigDecimal descuentoItems, BigDecimal descuentoCuenta, BigDecimal total) {

        public BigDecimal descuentos() {
            return descuentoItems.add(descuentoCuenta);
        }
    }

    /** Precio por cantidad de un plato, sin descuento. */
    public static BigDecimal importe(PedidoItem item) {
        return dinero(item.getPrecioUnitario().multiply(BigDecimal.valueOf(item.getCantidad())));
    }

    /**
     * Cuánto se descuenta de una base con esa regla. Sin regla (tipo null) es 0. El porcentaje se redondea al
     * céntimo; un monto mayor que la base se recorta a la base (nunca deja la base en negativo).
     */
    public static BigDecimal descuento(BigDecimal base, String tipo, BigDecimal valor) {
        if (tipo == null || valor == null || base == null || base.signum() <= 0 || valor.signum() <= 0) {
            return dinero(BigDecimal.ZERO);
        }
        BigDecimal monto = PORCENTAJE.equals(tipo)
                ? base.multiply(valor).divide(CIEN, 2, RoundingMode.HALF_UP)
                : valor;
        return dinero(monto.min(base));
    }

    /** El descuento de un plato. Un plato anulado no se cobra, así que tampoco descuenta nada. */
    public static BigDecimal descuentoItem(PedidoItem item) {
        if (PedidoItem.ANULADO.equals(item.getEstado())) {
            return dinero(BigDecimal.ZERO);
        }
        return descuento(importe(item), item.getDescuentoTipo(), item.getDescuentoValor());
    }

    /** Lo que queda para el descuento de la cuenta: lo pedido (sin anulados) menos los descuentos de cada plato. */
    public static BigDecimal baseCuenta(List<PedidoItem> items) {
        BigDecimal base = BigDecimal.ZERO;
        for (PedidoItem item : items) {
            if (!PedidoItem.ANULADO.equals(item.getEstado())) {
                base = base.add(importe(item)).subtract(descuentoItem(item));
            }
        }
        return dinero(base);
    }

    /** Subtotal, descuentos y total de la cuenta. Lo anulado no suma. */
    public static Totales totales(List<PedidoItem> items, String tipoCuenta, BigDecimal valorCuenta) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal descuentoItems = BigDecimal.ZERO;
        for (PedidoItem item : items) {
            if (PedidoItem.ANULADO.equals(item.getEstado())) {
                continue;
            }
            subtotal = subtotal.add(importe(item));
            descuentoItems = descuentoItems.add(descuentoItem(item));
        }
        BigDecimal base = subtotal.subtract(descuentoItems);
        BigDecimal descuentoCuenta = descuento(base, tipoCuenta, valorCuenta);
        return new Totales(dinero(subtotal), dinero(descuentoItems), descuentoCuenta,
                dinero(base.subtract(descuentoCuenta)));
    }

    /** Los totales de un pedido con su propio descuento de cuenta. */
    public static Totales totales(Pedido pedido, List<PedidoItem> items) {
        return totales(items, pedido.getDescuentoTipo(), pedido.getDescuentoValor());
    }

    private static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
