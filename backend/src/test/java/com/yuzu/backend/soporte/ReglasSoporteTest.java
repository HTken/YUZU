package com.yuzu.backend.soporte;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class ReglasSoporteTest {

    private final LocalDateTime ahora = LocalDateTime.of(2026, 12, 26, 15, 0);

    @Test
    void cadaCodigoEsDistintoYVaEnUnaDireccionWeb() {
        String uno = ReglasSoporte.nuevoCodigo();
        assertThat(uno).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(ReglasSoporte.nuevoCodigo()).isNotEqualTo(uno);
    }

    @Test
    void seGuardaLaHuellaYNoElCodigo() {
        String codigo = ReglasSoporte.nuevoCodigo();
        assertThat(ReglasSoporte.huella(codigo)).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(codigo)
                .isEqualTo(ReglasSoporte.huella(codigo));
    }

    @Test
    void sirveUnaSolaVezYAntesDeVencer() {
        assertThat(ReglasSoporte.sirve(ahora.plusMinutes(1), null, ahora)).isTrue();
        assertThat(ReglasSoporte.sirve(ahora, null, ahora)).isFalse();
        assertThat(ReglasSoporte.sirve(ahora.minusSeconds(1), null, ahora)).isFalse();
        assertThat(ReglasSoporte.sirve(ahora.plusMinutes(1), ahora.minusSeconds(5), ahora)).isFalse();
    }

    @Test
    void elNombreDeLaCuentaNoPuedeChocarConUnUsuarioNormal() {
        // Los usuarios normales solo pueden tener letras, números, punto, guion y guion bajo.
        assertThat(ReglasSoporte.USUARIO).doesNotMatch("[A-Za-z0-9._-]+");
    }
}
