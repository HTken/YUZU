package com.yuzu.backend.pago;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.yuzu.backend.pago.ReglasCulqiSuscripcion.AccionEvento;

class ReglasCulqiSuscripcionTest {

    // ----------------------------------------------------------- accionParaEvento

    @Test
    void unCobroExitosoSeRegistra() {
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.charge.succeeded"))
                .isEqualTo(AccionEvento.REGISTRAR_COBRO);
    }

    @Test
    void unCobroFallidoNoSeRegistraPeroSeAvisa() {
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.charge.failed"))
                .isEqualTo(AccionEvento.COBRO_FALLIDO);
    }

    @Test
    void unUpdateExitosoTambienSeRegistraPorqueElPanelDeCulqiNoOfreceCharge() {
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.update.succeeded"))
                .isEqualTo(AccionEvento.REGISTRAR_COBRO);
    }

    @Test
    void unaCancelacionMarcaLaSuscripcionInactiva() {
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.cancel.succeeded"))
                .isEqualTo(AccionEvento.CANCELAR);
    }

    @Test
    void otrosEventosNoHacenNada() {
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.creation.succeeded"))
                .isEqualTo(AccionEvento.NINGUNA);
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("subscription.trial.end"))
                .isEqualTo(AccionEvento.NINGUNA);
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("charge.creation.succeeded"))
                .isEqualTo(AccionEvento.NINGUNA);
        assertThat(ReglasCulqiSuscripcion.accionParaEvento("algo-que-no-existe"))
                .isEqualTo(AccionEvento.NINGUNA);
    }

    // ----------------------------------------------------------------- partirNombre

    @Test
    void separaNombreYApellido() {
        assertThat(ReglasCulqiSuscripcion.partirNombre("Juan Pérez")).containsExactly("Juan", "Pérez");
    }

    @Test
    void conVariosApellidosElRestoQuedaComoApellido() {
        assertThat(ReglasCulqiSuscripcion.partirNombre("María Luisa Gómez Torres"))
                .containsExactly("María", "Luisa Gómez Torres");
    }

    @Test
    void sinApellidoRepiteElNombreCompleto() {
        assertThat(ReglasCulqiSuscripcion.partirNombre("Admin")).containsExactly("Admin", "Admin");
    }

    @Test
    void limpiaEspaciosDeMasYAlRededor() {
        assertThat(ReglasCulqiSuscripcion.partirNombre("  Juan   Pérez  ")).containsExactly("Juan", "Pérez");
    }

    // ----------------------------------------------------------------- telefonoCulqi

    @Test
    void dejaSoloLosDigitosDelTelefono() {
        assertThat(ReglasCulqiSuscripcion.telefonoCulqi("+51 (01) 987-654.321")).isEqualTo("5101987654321");
    }

    @Test
    void cortaElTelefonoALosQuinceDigitosQueAceptaCulqi() {
        assertThat(ReglasCulqiSuscripcion.telefonoCulqi("+51 (01) 987-654.321")).hasSize(13);
        assertThat(ReglasCulqiSuscripcion.telefonoCulqi("123456789012345678")).hasSize(15);
    }

    @Test
    void unTelefonoYaLimpioQuedaIgual() {
        assertThat(ReglasCulqiSuscripcion.telefonoCulqi("987654321")).isEqualTo("987654321");
    }

    @Test
    void elNombreDelPlanEnCulqiLlevaElPrecioParaQueCadaPrecioTengaSuPlan() {
        assertThat(ReglasCulqiSuscripcion.nombreCortoPlan("ESTANDAR", new java.math.BigDecimal("129.00")))
                .isEqualTo("yuzu-estandar-12900");
        assertThat(ReglasCulqiSuscripcion.nombreCortoPlan("PREMIUM_PLUS", new java.math.BigDecimal("149.9")))
                .isEqualTo("yuzu-premium-plus-14990");
    }

    @Test
    void unaSuscripcionCanceladaOVencidaEnCulqiYaNoCobra() {
        // Según Culqi: 1 Creada, 2 Periodo de prueba, 3 Activa, 4 Cancelada, 5 En cola, 6 Vencida.
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(4)).isTrue();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(6L)).isTrue();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra("4")).isTrue();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(4.0)).isTrue();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(3)).isFalse();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(1)).isFalse();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(5)).isFalse();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra(null)).isFalse();
        assertThat(ReglasCulqiSuscripcion.yaNoCobra("activa")).isFalse();
    }
}
