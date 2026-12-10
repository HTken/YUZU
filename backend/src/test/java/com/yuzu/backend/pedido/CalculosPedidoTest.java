package com.yuzu.backend.pedido;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculosPedidoTest {

    private static PedidoItem item(String precio, int cantidad) {
        PedidoItem i = new PedidoItem();
        i.setPrecioUnitario(new BigDecimal(precio));
        i.setCantidad(cantidad);
        i.setEstado(PedidoItem.ENVIADO);
        return i;
    }

    private static PedidoItem conDescuento(PedidoItem i, String tipo, String valor) {
        i.setDescuentoTipo(tipo);
        i.setDescuentoValor(new BigDecimal(valor));
        return i;
    }

    // ------------------------------------------------------------ descuento

    @Test
    void sinReglaNoDescuentaNada() {
        assertThat(CalculosPedido.descuento(new BigDecimal("50.00"), null, null)).isEqualByComparingTo("0");
    }

    @Test
    void porcentajeSeRedondeaAlCentimo() {
        // 10 % de 32.55 = 3.255 -> 3.26
        assertThat(CalculosPedido.descuento(new BigDecimal("32.55"), CalculosPedido.PORCENTAJE, new BigDecimal("10")))
                .isEqualByComparingTo("3.26");
    }

    @Test
    void montoMayorQueLaBaseSeRecortaALaBase() {
        assertThat(CalculosPedido.descuento(new BigDecimal("8.00"), CalculosPedido.MONTO, new BigDecimal("10")))
                .isEqualByComparingTo("8.00");
    }

    @Test
    void cienPorCientoDejaEnCero() {
        assertThat(CalculosPedido.descuento(new BigDecimal("45.00"), CalculosPedido.PORCENTAJE, new BigDecimal("100")))
                .isEqualByComparingTo("45.00");
    }

    // -------------------------------------------------------------- totales

    @Test
    void sinDescuentosElTotalEsElSubtotal() {
        CalculosPedido.Totales t = CalculosPedido.totales(List.of(item("32.00", 1), item("5.00", 2)), null, null);
        assertThat(t.subtotal()).isEqualByComparingTo("42.00");
        assertThat(t.descuentos()).isEqualByComparingTo("0");
        assertThat(t.total()).isEqualByComparingTo("42.00");
    }

    @Test
    void elDescuentoDeLaCuentaSeAplicaDespuesDelDeCadaPlato() {
        // Lomo 2 x 30 = 60 con 10 % -> 6; gaseosa 10 sin descuento. Queda 64; 5 soles a la cuenta -> 59.
        PedidoItem lomo = conDescuento(item("30.00", 2), CalculosPedido.PORCENTAJE, "10");
        PedidoItem gaseosa = item("10.00", 1);

        CalculosPedido.Totales t = CalculosPedido.totales(List.of(lomo, gaseosa), CalculosPedido.MONTO,
                new BigDecimal("5"));

        assertThat(t.subtotal()).isEqualByComparingTo("70.00");
        assertThat(t.descuentoItems()).isEqualByComparingTo("6.00");
        assertThat(t.descuentoCuenta()).isEqualByComparingTo("5.00");
        assertThat(t.descuentos()).isEqualByComparingTo("11.00");
        assertThat(t.total()).isEqualByComparingTo("59.00");
    }

    @Test
    void porcentajeDeLaCuentaSeCalculaSobreLoQueQuedaDespuesDeLosPlatos() {
        // 100 - 20 del plato = 80; 10 % de 80 = 8 (no 10).
        PedidoItem plato = conDescuento(item("100.00", 1), CalculosPedido.MONTO, "20");

        CalculosPedido.Totales t = CalculosPedido.totales(List.of(plato), CalculosPedido.PORCENTAJE,
                new BigDecimal("10"));

        assertThat(t.descuentoCuenta()).isEqualByComparingTo("8.00");
        assertThat(t.total()).isEqualByComparingTo("72.00");
    }

    @Test
    void unPlatoAnuladoNoSumaNiDescuenta() {
        PedidoItem anulado = conDescuento(item("40.00", 1), CalculosPedido.MONTO, "5");
        anulado.setEstado(PedidoItem.ANULADO);

        CalculosPedido.Totales t = CalculosPedido.totales(List.of(anulado, item("20.00", 1)), null, null);

        assertThat(t.subtotal()).isEqualByComparingTo("20.00");
        assertThat(t.descuentoItems()).isEqualByComparingTo("0");
        assertThat(t.total()).isEqualByComparingTo("20.00");
    }

    @Test
    void siSeAnulaUnPlatoElMontoDeLaCuentaSeRecortaYNuncaQuedaNegativo() {
        // Se dieron 30 soles de descuento a la cuenta cuando era de 50; luego se anuló un plato y quedó en 20.
        PedidoItem anulado = item("30.00", 1);
        anulado.setEstado(PedidoItem.ANULADO);

        CalculosPedido.Totales t = CalculosPedido.totales(List.of(anulado, item("20.00", 1)), CalculosPedido.MONTO,
                new BigDecimal("30"));

        assertThat(t.descuentoCuenta()).isEqualByComparingTo("20.00");
        assertThat(t.total()).isEqualByComparingTo("0.00");
    }

    @Test
    void elDescuentoPorcentualDeUnPlatoSigueLaCantidad() {
        PedidoItem plato = conDescuento(item("10.00", 1), CalculosPedido.PORCENTAJE, "50");
        assertThat(CalculosPedido.descuentoItem(plato)).isEqualByComparingTo("5.00");

        plato.setCantidad(3);
        assertThat(CalculosPedido.descuentoItem(plato)).isEqualByComparingTo("15.00");
    }

    @Test
    void elEnvioSeSumaAlTotalYNoTieneDescuento() {
        // 60 con 10 % a la cuenta = 54, más S/ 5 de envío = 59.
        CalculosPedido.Totales t = CalculosPedido.totales(List.of(item("30.00", 2)), CalculosPedido.PORCENTAJE,
                new BigDecimal("10"), new BigDecimal("5.00"));
        assertThat(t.subtotal()).isEqualByComparingTo("60.00");
        assertThat(t.descuentoCuenta()).isEqualByComparingTo("6.00");
        assertThat(t.envio()).isEqualByComparingTo("5.00");
        assertThat(t.total()).isEqualByComparingTo("59.00");
    }

    @Test
    void sinEnvioElEnvioEsCero() {
        assertThat(CalculosPedido.totales(List.of(item("10.00", 1)), null, null).envio()).isEqualByComparingTo("0");
    }

    @Test
    void baseCuentaEsLoQueQuedaDespuesDeLosPlatos() {
        PedidoItem plato = conDescuento(item("25.00", 2), CalculosPedido.MONTO, "10");
        assertThat(CalculosPedido.baseCuenta(List.of(plato, item("5.00", 1)))).isEqualByComparingTo("45.00");
    }
}
