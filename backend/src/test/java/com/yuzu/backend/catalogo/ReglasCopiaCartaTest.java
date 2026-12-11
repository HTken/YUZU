package com.yuzu.backend.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReglasCopiaCartaTest {

    @Test
    void elMismoPlatoSinImportarMayusculasTildesNiEspacios() {
        assertThat(ReglasCopiaCarta.clave("  Lomo   Saltado ")).isEqualTo(ReglasCopiaCarta.clave("lomo saltado"));
        assertThat(ReglasCopiaCarta.clave("Café")).isEqualTo(ReglasCopiaCarta.clave("CAFE"));
        assertThat(ReglasCopiaCarta.clave("Ají de gallina")).isNotEqualTo(ReglasCopiaCarta.clave("Ají de pollo"));
    }

    @Test
    void elCupoNuncaEsNegativo() {
        assertThat(ReglasCopiaCarta.cupo(10, 100)).isEqualTo(90);
        assertThat(ReglasCopiaCarta.cupo(120, 100)).isZero();
    }

    @Test
    void elAvisoDiceLoQueNoSeCopioYPorQue() {
        assertThat(ReglasCopiaCarta.aviso(0, 0, 100, 0, 50, 0)).isNull();
        assertThat(ReglasCopiaCarta.aviso(1, 0, 100, 0, 50, 0)).isEqualTo("1 producto ya existía y no se cambió.");
        assertThat(ReglasCopiaCarta.aviso(3, 0, 100, 0, 50, 0)).isEqualTo("3 productos ya existían y no se cambiaron.");
        assertThat(ReglasCopiaCarta.aviso(0, 3, 100, 2, 50, 1))
                .contains("3 productos no se copiaron porque el plan de esta sucursal permite hasta 100 productos")
                .contains("2 insumos no se copiaron porque el plan permite hasta 50 insumos")
                .contains("1 receta no se copió porque a esta sucursal le faltan sus insumos");
    }
}
