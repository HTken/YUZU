package com.yuzu.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class ReglasCodigosRespaldoTest {

    @Test
    void generaDiezCodigosDistintosConLaFormaDeSiempre() {
        List<String> codigos = ReglasCodigosRespaldo.generar(new Random(7));
        assertThat(codigos).hasSize(10);
        assertThat(new HashSet<>(codigos)).hasSize(10);
        assertThat(codigos).allMatch(c -> c.matches("[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}"));
    }

    @Test
    void nuncaUsaLetrasQueSeConfundenAlCopiarlasAMano() {
        String todos = String.join("", ReglasCodigosRespaldo.generar(new Random(1)))
                + String.join("", ReglasCodigosRespaldo.generar(new Random(2)));
        assertThat(todos).doesNotContain("0", "O", "1", "I");
    }

    @Test
    void siDosGeneracionesSeRepitenIgualSonDiezDistintos() {
        // Un generador "trucado" que repite el mismo código varias veces: igual entrega 10 distintos.
        Random repetido = new Random() {
            private int vueltas;

            @Override
            public int nextInt(int limite) {
                return (vueltas++ / 24) % limite;
            }
        };
        assertThat(new HashSet<>(ReglasCodigosRespaldo.generar(repetido))).hasSize(10);
    }

    @Test
    void aceptaElCodigoEscritoConEspaciosGuionesOMinusculas() {
        assertThat(ReglasCodigosRespaldo.normalizar("K7MP-X9QR")).isEqualTo("K7MPX9QR");
        assertThat(ReglasCodigosRespaldo.normalizar(" k7mp x9qr ")).isEqualTo("K7MPX9QR");
        assertThat(ReglasCodigosRespaldo.normalizar("k7mpx9qr")).isEqualTo("K7MPX9QR");
    }

    @Test
    void unCodigoDeLaAppOAlgoMalEscritoNoEsUnCodigoDeRespaldo() {
        assertThat(ReglasCodigosRespaldo.normalizar("123456")).isNull();
        assertThat(ReglasCodigosRespaldo.normalizar("K7MP-X9Q")).isNull();
        assertThat(ReglasCodigosRespaldo.normalizar("K7MP-X9QRT")).isNull();
        assertThat(ReglasCodigosRespaldo.normalizar("K7MP-X9Q0")).isNull();
        assertThat(ReglasCodigosRespaldo.normalizar("")).isNull();
        assertThat(ReglasCodigosRespaldo.normalizar(null)).isNull();
    }

    @Test
    void laHuellaEsSiempreLaMismaParaElMismoCodigoYNoLoMuestra() {
        String huella = ReglasCodigosRespaldo.huella("K7MPX9QR");
        assertThat(huella).hasSize(64).matches("[0-9a-f]{64}").doesNotContain("K7MP");
        assertThat(ReglasCodigosRespaldo.huella(ReglasCodigosRespaldo.normalizar("k7mp-x9qr"))).isEqualTo(huella);
        assertThat(ReglasCodigosRespaldo.huella("K7MPX9QS")).isNotEqualTo(huella);
    }
}
