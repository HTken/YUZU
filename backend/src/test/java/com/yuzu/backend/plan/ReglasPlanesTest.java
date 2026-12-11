package com.yuzu.backend.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasPlanesTest {

    private static ReglasPlanes.Datos datos(String precio, int usuarios, int productos, int mesas, int insumos) {
        return ReglasPlanes.datos("Estándar", new BigDecimal(precio), usuarios, productos, mesas, insumos);
    }

    @Test
    void aceptaUnPlanBienEscritoYLimpiaElNombre() {
        ReglasPlanes.Datos d = ReglasPlanes.datos("  Premium   Plus ", new BigDecimal("149.9"), 30, 500, 60, 400);
        assertThat(d.nombre()).isEqualTo("Premium Plus");
        assertThat(d.precio()).isEqualByComparingTo("149.90");
        assertThat(d.precio().scale()).isEqualTo(2);
        assertThat(d.maxMesas()).isEqualTo(60);
    }

    @Test
    void rechazaNombrePrecioYLimitesFueraDeRango() {
        assertThatThrownBy(() -> ReglasPlanes.datos(" ", new BigDecimal("50"), 1, 1, 1, 1))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("nombre del plan");
        assertThatThrownBy(() -> ReglasPlanes.datos("x".repeat(41), new BigDecimal("50"), 1, 1, 1, 1))
                .hasMessageContaining("hasta 40");
        assertThatThrownBy(() -> datos("4.99", 1, 1, 1, 1)).hasMessageContaining("entre S/ 5.00 y S/ 10,000.00");
        assertThatThrownBy(() -> datos("10000.01", 1, 1, 1, 1)).hasMessageContaining("entre S/ 5.00");
        assertThatThrownBy(() -> datos("49.999", 1, 1, 1, 1)).hasMessageContaining("2 decimales");
        assertThatThrownBy(() -> ReglasPlanes.datos("Plan", null, 1, 1, 1, 1)).hasMessageContaining("precio mensual");
        assertThatThrownBy(() -> datos("50", 0, 1, 1, 1)).hasMessageContaining("límite de usuarios");
        assertThatThrownBy(() -> datos("50", 1, 1, 10_001, 1)).hasMessageContaining("límite de mesas");
        assertThatThrownBy(() -> ReglasPlanes.datos("Plan", new BigDecimal("50"), 1, null, 1, 1))
                .hasMessageContaining("límite de productos");
    }

    @Test
    void doNombresIgualesSinImportarMayusculasNiTildes() {
        assertThat(ReglasPlanes.mismoNombre("Estándar", " estandar ")).isTrue();
        assertThat(ReglasPlanes.mismoNombre("Estándar", "Estándar Plus")).isFalse();
    }

    @Test
    void elCodigoSaleDelNombreSinTildesYNoSeRepite() {
        assertThat(ReglasPlanes.codigoNuevo("Premium Plus", List.of())).isEqualTo("PREMIUM_PLUS");
        assertThat(ReglasPlanes.codigoNuevo("Básico (2026)", List.of())).isEqualTo("BASICO_2026");
        assertThat(ReglasPlanes.codigoNuevo("Estándar", List.of("ESENCIAL", "ESTANDAR"))).isEqualTo("ESTANDAR_2");
        assertThat(ReglasPlanes.codigoNuevo("Estándar", List.of("ESTANDAR", "estandar_2"))).isEqualTo("ESTANDAR_3");
        assertThat(ReglasPlanes.codigoNuevo("¡¡!!", List.of())).isEqualTo("PLAN");
        String largo = ReglasPlanes.codigoNuevo("Plan para cadenas grandes de restaurantes", List.of());
        assertThat(largo).hasSizeLessThanOrEqualTo(20).doesNotEndWith("_");
        assertThat(ReglasPlanes.codigoNuevo("Plan para cadenas grandes de restaurantes", List.of(largo)))
                .hasSizeLessThanOrEqualTo(20).endsWith("_2");
    }

    @Test
    void avisaSoloLosLimitesQueElRestauranteYaPasa() {
        ReglasPlanes.Uso uso = new ReglasPlanes.Uso(4, 80, 15, 30);
        List<ReglasPlanes.Exceso> excesos = ReglasPlanes.excesos(uso, datos("129", 10, 80, 10, 20));
        assertThat(excesos).extracting(ReglasPlanes.Exceso::texto).containsExactly(
                "15 mesas activas (el límite nuevo es 10)", "30 insumos activos (el límite nuevo es 20)");
        assertThat(ReglasPlanes.excesos(uso, datos("129", 10, 100, 20, 100))).isEmpty();
    }

    @Test
    void elMismoPrecioConOtrosCerosNoEsUnCambio() {
        assertThat(ReglasPlanes.cambiaPrecio(new BigDecimal("129"), new BigDecimal("129.00"))).isFalse();
        assertThat(ReglasPlanes.cambiaPrecio(new BigDecimal("129.00"), new BigDecimal("149.00"))).isTrue();
    }
}
