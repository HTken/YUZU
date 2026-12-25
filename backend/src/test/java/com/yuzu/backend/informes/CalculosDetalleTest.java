package com.yuzu.backend.informes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Los cálculos de los informes de detalle, sin base de datos. */
class CalculosDetalleTest {

    private static final LocalDateTime CUANDO = LocalDateTime.of(2026, 12, 20, 18, 0);
    private static final Map<Long, String> MESAS = Map.of(1L, "Mesa 1");

    @Test
    void canalesMozosYPropinas() {
        List<FilasDetalle.Cuenta> cuentas = List.of(
                cuenta(1, "MESA", "Ana", "60.00", "6.00", "YAPE"),
                cuenta(2, "MESA", "Luis", "20.00", "0.00", null),
                cuenta(3, "DELIVERY", "Ana", "20.00", "2.00", "EFECTIVO"));

        var canales = CalculosDetalle.canales(cuentas);
        assertThat(canales).extracting(DetalleDtos.Canal::canal).containsExactly("MESA", "PARA_LLEVAR", "DELIVERY");
        assertThat(canales.get(0).total()).isEqualByComparingTo("80.00");
        assertThat(canales.get(0).parte()).isEqualByComparingTo("80.0");
        assertThat(canales.get(1).cuentas()).isZero();
        assertThat(canales.get(1).parte()).isEqualByComparingTo("0");

        var mozos = CalculosDetalle.mozos(null, cuentas);
        assertThat(mozos).extracting(DetalleDtos.Mozo::mozo).containsExactly("Ana", "Luis");
        assertThat(mozos.get(0).mesas()).isEqualTo(1);
        assertThat(mozos.get(0).ticketPromedio()).isEqualByComparingTo("40.00");
        assertThat(mozos.get(0).propinas()).isEqualByComparingTo("8.00");

        assertThat(CalculosDetalle.propinasPorMozo(null, cuentas)).singleElement()
                .satisfies(p -> assertThat(p.total()).isEqualByComparingTo("8.00"));
        var metodos = CalculosDetalle.propinasPorMetodo(cuentas, List.of("EFECTIVO", "YAPE", "PLIN", "TARJETA"));
        assertThat(metodos.get(0).total()).isEqualByComparingTo("2.00");
        assertThat(metodos.get(1).total()).isEqualByComparingTo("6.00");
        assertThat(CalculosDetalle.detallePropinas(null, cuentas, MESAS)).extracting(DetalleDtos.Propina::lugar)
                .containsExactly("Mesa 1", "Delivery N.° 3");
    }

    @Test
    void descuentosConSusMotivos() {
        var conDescuento = new FilasDetalle.Cuenta(1L, 7, CUANDO, "MESA", "Ana", 1L, null, new BigDecimal("0.00"),
                new BigDecimal("30.00"), BigDecimal.ZERO, null, "PORCENTAJE", new BigDecimal("100.00"), "Cumpleaños",
                "Frankie", 0);
        var sinDescuento = cuenta(2, "MESA", "Ana", "20.00", "0.00", null);
        var platos = List.of(new FilasDetalle.PlatoConDescuento(1L, "Ceviche", "Salió frío", "Frankie"));

        var lista = CalculosDetalle.descuentos(null, List.of(conDescuento, sinDescuento), platos, MESAS);

        assertThat(lista).singleElement().satisfies(d -> {
            assertThat(d.cortesia()).isTrue();
            assertThat(d.motivo()).isEqualTo("Cuenta 100 %: Cumpleaños · Ceviche: Salió frío");
            assertThat(d.por()).isEqualTo("Frankie");
        });
    }

    @Test
    void margenSegunRecetaYUltimoPrecio() {
        var vendidos = List.of(
                new ProductoFila(10L, "Ceviche", "Marina", 3L, new BigDecimal("60.00")),
                new ProductoFila(11L, "Choros", "Marina", 1L, new BigDecimal("18.00")),
                new ProductoFila(12L, "Kola", "Bebidas", 2L, new BigDecimal("8.00")));
        var costos = CalculosDetalle.costoPorUnidad(
                List.of(new FilasDetalle.Costo(100L, new BigDecimal("80.00"), new BigDecimal("4.000"))));
        // Ceviche: 0.25 kg de pescado a S/ 20 el kilo. Choros: usa un insumo sin precio. Kola: sin receta.
        var recetas = Map.of(10L, Map.of(100L, new BigDecimal("0.250")), 11L, Map.of(101L, BigDecimal.ONE));

        var productos = CalculosDetalle.juntarMargen(CalculosDetalle.margen(vendidos, recetas, costos));
        var resumen = CalculosDetalle.resumenMargen("2026-12-20", "2026-12-20", productos);

        assertThat(productos.get(0).costo()).isEqualByComparingTo("15.00");
        assertThat(productos.get(0).ganancia()).isEqualByComparingTo("45.00");
        assertThat(productos.get(0).margen()).isEqualByComparingTo("75.0");
        assertThat(productos).extracting(DetalleDtos.MargenProducto::estado)
                .containsExactly("OK", "SIN_COSTO", "SIN_RECETA");
        assertThat(resumen.venta()).isEqualByComparingTo("60.00");
        assertThat(resumen.ganancia()).isEqualByComparingTo("45.00");
        assertThat(resumen.sinCalcular()).isEqualTo(2);
    }

    @Test
    void margenDeVariasSucursalesSeJuntaPorNombre() {
        var uno = new DetalleDtos.MargenProducto("Ceviche", "Marina", 2, new BigDecimal("40.00"),
                new BigDecimal("10.00"), new BigDecimal("30.00"), new BigDecimal("75.0"), "OK");
        var otro = new DetalleDtos.MargenProducto("ceviche", "Marina", 1, new BigDecimal("20.00"),
                new BigDecimal("8.00"), new BigDecimal("12.00"), new BigDecimal("60.0"), "OK");

        assertThat(CalculosDetalle.juntarMargen(List.of(uno, otro))).singleElement().satisfies(p -> {
            assertThat(p.unidades()).isEqualTo(3);
            assertThat(p.ganancia()).isEqualByComparingTo("42.00");
            assertThat(p.margen()).isEqualByComparingTo("70.0");
        });
    }

    private static FilasDetalle.Cuenta cuenta(long id, String tipo, String mozo, String total, String propina,
                                              String metodoPropina) {
        Long mesa = "MESA".equals(tipo) ? 1L : null;
        Integer orden = "MESA".equals(tipo) ? null : (int) id;
        return new FilasDetalle.Cuenta(id, (int) id, CUANDO, tipo, mozo, mesa, orden, new BigDecimal(total),
                BigDecimal.ZERO, new BigDecimal(propina), metodoPropina, null, null, null, null, 0);
    }
}
