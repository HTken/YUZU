package com.yuzu.backend.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasPrecioTest {

    /** El 4 de enero de 2027 es lunes. */
    private static final LocalDate LUNES = LocalDate.of(2027, 1, 4);

    @Test
    void cadaDiaTieneSuPrecio() {
        Producto producto = new Producto();
        producto.setPrecio(new BigDecimal("10.00"));
        assertThat(ReglasPrecio.delDia(producto, LUNES.plusDays(5))).isEqualByComparingTo("10");

        producto.setPreciosDia(precios("10", "10", "10", "10", "10", "12", "11.50"));
        assertThat(ReglasPrecio.delDia(producto, LUNES)).isEqualByComparingTo("10");
        assertThat(ReglasPrecio.delDia(producto, LUNES.plusDays(5))).isEqualByComparingTo("12");
        assertThat(ReglasPrecio.delDia(producto, LUNES.plusDays(6))).isEqualByComparingTo("11.50");
        assertThat(ReglasPrecio.delDia(producto, LUNES.plusDays(7))).isEqualByComparingTo("10");
    }

    @Test
    void hacenFaltaLosSietePreciosBienEscritos() {
        assertThat(ReglasPrecio.semana(null)).isNull();
        assertThat(ReglasPrecio.semana(precios("1", "2", "3", "4", "5", "6", "7.5")).get(6).toPlainString())
                .isEqualTo("7.50");
        assertThatThrownBy(() -> ReglasPrecio.semana(precios("1", "2", "3", "4", "5", "6")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("7 días");
        assertThatThrownBy(() -> ReglasPrecio.semana(precios("1", "2", "3", "4", "5", "6", "0")))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> ReglasPrecio.semana(precios("1", "2", "3", "4", "5", "6", "7.555")))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> ReglasPrecio.semana(Collections.nCopies(7, null)))
                .isInstanceOf(ResponseStatusException.class);
    }

    private static List<BigDecimal> precios(String... valores) {
        return Stream.of(valores).map(BigDecimal::new).toList();
    }
}
