package com.yuzu.backend.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class ReglasCostoTest {

    private static final LocalDateTime LUNES = LocalDateTime.of(2026, 12, 28, 12, 0);

    @Test
    void laMermaSubeElCostoReal() {
        var vigente = ReglasCosto.vigente(insumo("10", "160.00", LUNES, "5"), null);

        assertThat(vigente.unitario()).isEqualByComparingTo("16");
        assertThat(vigente.real()).isEqualByComparingTo("16.842105");
        assertThat(vigente.origen()).isEqualTo("FICHA");
        assertThat(ReglasCosto.vigente(insumo("4", "80.00", LUNES, "0"), null).real()).isEqualByComparingTo("20");
    }

    @Test
    void mandaLoMasNuevo() {
        var ficha = insumo("10", "160.00", LUNES, "0");

        assertThat(ReglasCosto.vigente(ficha, entrada(LUNES.plusDays(1))).origen()).isEqualTo("COMPRA");
        assertThat(ReglasCosto.vigente(ficha, entrada(LUNES.minusDays(1))).origen()).isEqualTo("FICHA");
        assertThat(ReglasCosto.vigente(insumo(null, null, null, "0"), entrada(LUNES)).unitario())
                .isEqualByComparingTo("20");
        assertThat(ReglasCosto.vigente(insumo(null, null, null, "0"), null)).isNull();
    }

    private static Insumo insumo(String cantidad, String total, LocalDateTime cuando, String merma) {
        Insumo insumo = new Insumo();
        insumo.setPresentacionCantidad(cantidad == null ? null : new BigDecimal(cantidad));
        insumo.setPresentacionCosto(total == null ? null : new BigDecimal(total));
        insumo.setCostoEn(cuando);
        insumo.setMermaPct(new BigDecimal(merma));
        return insumo;
    }

    /** 30 unidades a S/ 600: S/ 20 cada una. */
    private static MovimientoInsumo entrada(LocalDateTime cuando) {
        MovimientoInsumo entrada = new MovimientoInsumo();
        entrada.setCantidad(new BigDecimal("30"));
        entrada.setCostoTotal(new BigDecimal("600.00"));
        entrada.setCreadoEn(cuando);
        return entrada;
    }
}
