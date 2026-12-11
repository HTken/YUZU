package com.yuzu.backend.informes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculosSucursalesTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void losMetodosDePagoSeSumanEntreSucursales() {
        List<MetodoFila> juntos = CalculosSucursales.juntarMetodos(List.of(
                new MetodoFila("EFECTIVO", d("100.00"), 3L), new MetodoFila("YAPE", d("20.00"), 1L),
                new MetodoFila("EFECTIVO", d("50.50"), 2L)));
        assertThat(juntos).hasSize(2);
        assertThat(juntos.get(0).total()).isEqualByComparingTo("150.50");
        assertThat(juntos.get(0).cuentas()).isEqualTo(5L);
    }

    @Test
    void elMismoPlatoDeDosSucursalesSeSumaPorNombre() {
        // Cada sucursal tiene su propio id del plato; el nombre puede venir con otra tilde o mayúscula.
        List<ProductoFila> juntos = CalculosSucursales.juntarProductos(List.of(
                new ProductoFila(1L, "Ají de gallina", "Platos", 4L, d("100")),
                new ProductoFila(9L, "AJI DE GALLINA", "Fondos", 2L, d("56")),
                new ProductoFila(2L, "Chicha", "Bebidas", 3L, d("24"))));
        assertThat(juntos).hasSize(2);
        assertThat(juntos.get(0).nombre()).isEqualTo("Ají de gallina");
        assertThat(juntos.get(0).categoria()).isEqualTo("Platos");
        assertThat(juntos.get(0).cantidad()).isEqualTo(6L);
        assertThat(juntos.get(0).importe()).isEqualByComparingTo("156");
    }

    @Test
    void losInsumosSeJuntanPorNombreYUnidad() {
        List<InsumoPeriodoDto> juntos = CalculosSucursales.juntarInsumos(List.of(
                new InsumoPeriodoDto(1L, "Pollo", "KG", d("2"), d("0"), d("5"), d("40"), d("0")),
                new InsumoPeriodoDto(8L, "pollo", "KG", d("3"), d("1"), d("0"), d("0"), d("0.5")),
                new InsumoPeriodoDto(9L, "Pollo", "UNIDAD", d("1"), d("0"), d("0"), d("0"), d("0"))));
        assertThat(juntos).hasSize(2);
        InsumoPeriodoDto kilos = juntos.get(0);
        assertThat(kilos.unidad()).isEqualTo("KG");
        assertThat(kilos.consumo()).isEqualByComparingTo("5");
        assertThat(kilos.merma()).isEqualByComparingTo("1");
        assertThat(kilos.compras()).isEqualByComparingTo("40");
        assertThat(kilos.faltante()).isEqualByComparingTo("0.5");
    }

    @Test
    void laParteDeCadaSucursalEnElTotal() {
        assertThat(CalculosSucursales.parte(d("30"), d("120"))).isEqualByComparingTo("25.0");
        assertThat(CalculosSucursales.parte(d("0"), d("0"))).isEqualByComparingTo("0.0");
    }
}
