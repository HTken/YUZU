package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReglasClaveSuperadminTest {

    @Test
    void aceptaUnaClaveDe12a64Caracteres() {
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "x".repeat(12))).isNull();
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "x".repeat(64))).isNull();
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "Ceviche con ají 2026")).isNull();
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "x".repeat(11))).contains("entre 12 y 64");
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "x".repeat(65))).contains("entre 12 y 64");
    }

    @Test
    void pideEscribirlaSiVieneVacia() {
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "")).isEqualTo("Escribe la contraseña nueva.");
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", null)).isEqualTo("Escribe la contraseña nueva.");
    }

    @Test
    void noAceptaEspaciosPegadosNiQueContengaElUsuario() {
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", " Lima-Ceviche-2026")).contains("espacio");
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("dueno", "Lima-Ceviche-2026 ")).contains("espacio");
        assertThat(ReglasClaveSuperadmin.problemaClaveNueva("Dueno.Yuzu", "mi-clave-dueno.yuzu-1"))
                .isEqualTo("La contraseña nueva no puede contener tu usuario.");
    }

    @Test
    void laSesionSirveSoloConLaVersionDeAhora() {
        assertThat(ReglasClaveSuperadmin.sesionVigente(0, 0)).isTrue();
        assertThat(ReglasClaveSuperadmin.sesionVigente(3, 3)).isTrue();
        assertThat(ReglasClaveSuperadmin.sesionVigente(2, 3)).isFalse();
        // Los tokens de antes de V30 no traen la versión: valen como 0 hasta el primer cambio de contraseña.
        assertThat(ReglasClaveSuperadmin.sesionVigente(null, 0)).isTrue();
        assertThat(ReglasClaveSuperadmin.sesionVigente(null, 1)).isFalse();
        assertThat(ReglasClaveSuperadmin.siguienteVersion(3)).isEqualTo(4);
    }
}
