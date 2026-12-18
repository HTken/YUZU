package com.yuzu.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.yuzu.backend.auth.ReglasCodigosCorreo.Estado;
import com.yuzu.backend.auth.ReglasCodigosCorreo.Proposito;

class ReglasCodigosCorreoTest {

    private static final String SECRETO = "secreto-de-pruebas-0123456789-0123456789";

    @Test
    void losCodigosSonDeSeisNumerosYPuedenEmpezarConCero() {
        Random azar = new Random(7);
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String codigo = ReglasCodigosCorreo.generar(azar);
            assertThat(codigo).matches("\\d{6}");
            vistos.add(codigo);
        }
        assertThat(vistos).hasSizeGreaterThan(1990);
        assertThat(vistos).anyMatch(c -> c.startsWith("0"));
    }

    @Test
    void loEscritoSeAceptaConEspaciosOGuiones() {
        assertThat(ReglasCodigosCorreo.normalizar(" 482 913 ")).isEqualTo("482913");
        assertThat(ReglasCodigosCorreo.normalizar("482-913")).isEqualTo("482913");
        assertThat(ReglasCodigosCorreo.normalizar("48291")).isNull();
        assertThat(ReglasCodigosCorreo.normalizar("48291a")).isNull();
        assertThat(ReglasCodigosCorreo.normalizar(null)).isNull();
    }

    @Test
    void laHuellaDependeDelSecretoDeLaPersonaYDeParaQueEs() {
        String h = ReglasCodigosCorreo.huella(SECRETO, 5, Proposito.RECUPERAR_CLAVE, "123456");
        assertThat(h).hasSize(64).doesNotContain("123456");
        assertThat(ReglasCodigosCorreo.coinciden(h,
                ReglasCodigosCorreo.huella(SECRETO, 5, Proposito.RECUPERAR_CLAVE, "123456"))).isTrue();
        // El mismo código no le sirve a otra persona, ni para otra cosa, ni con otro secreto.
        assertThat(h).isNotEqualTo(ReglasCodigosCorreo.huella(SECRETO, 6, Proposito.RECUPERAR_CLAVE, "123456"));
        assertThat(h).isNotEqualTo(ReglasCodigosCorreo.huella(SECRETO, 5, Proposito.CONFIRMAR_CORREO, "123456"));
        assertThat(h).isNotEqualTo(ReglasCodigosCorreo.huella("otro-secreto-0123456789-0123456789", 5,
                Proposito.RECUPERAR_CLAVE, "123456"));
        assertThat(ReglasCodigosCorreo.coinciden(h, null)).isFalse();
    }

    @Test
    void unCodigoSirveQuinceMinutosCincoIntentosYUnaSolaVez() {
        LocalDateTime creado = LocalDateTime.of(2026, 12, 18, 12, 0);
        LocalDateTime vence = creado.plusMinutes(ReglasCodigosCorreo.MINUTOS_VALIDEZ);
        assertThat(ReglasCodigosCorreo.estado(vence, null, 0, creado.plusMinutes(14))).isEqualTo(Estado.VIGENTE);
        assertThat(ReglasCodigosCorreo.estado(vence, null, 0, creado.plusMinutes(15))).isEqualTo(Estado.VENCIDO);
        assertThat(ReglasCodigosCorreo.estado(vence, null, 4, creado)).isEqualTo(Estado.VIGENTE);
        assertThat(ReglasCodigosCorreo.estado(vence, null, 5, creado)).isEqualTo(Estado.AGOTADO);
        assertThat(ReglasCodigosCorreo.estado(vence, creado, 0, creado)).isEqualTo(Estado.USADO);
        assertThat(ReglasCodigosCorreo.puedeMandarOtro(2)).isTrue();
        assertThat(ReglasCodigosCorreo.puedeMandarOtro(3)).isFalse();
    }

    @Test
    void elCorreoSeLimpiaYSeEnmascara() {
        assertThat(ReglasCodigosCorreo.normalizarCorreo("  Kenji.Tanaka@Gmail.COM ")).isEqualTo("kenji.tanaka@gmail.com");
        assertThat(ReglasCodigosCorreo.normalizarCorreo("kenji@gmail")).isNull();
        assertThat(ReglasCodigosCorreo.normalizarCorreo("ken ji@gmail.com")).isNull();
        assertThat(ReglasCodigosCorreo.normalizarCorreo("a".repeat(141) + "@gmail.com")).isNull();
        assertThat(ReglasCodigosCorreo.enmascarar("kenji@gmail.com")).isEqualTo("ke•••@gmail.com");
        assertThat(ReglasCodigosCorreo.enmascarar("k@gmail.com")).isEqualTo("k•••@gmail.com");
    }

    @Test
    void laContrasenaNuevaTieneDe8a64SinEspaciosPegadosNiElUsuario() {
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", "ceviche-2027")).isNull();
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", "corta7")).contains("entre 8 y 64");
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", "x".repeat(65))).contains("entre 8 y 64");
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", " ceviche-2027")).contains("espacio");
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", "mi-clave-PEPE-1")).contains("tu usuario");
        assertThat(ReglasCodigosCorreo.problemaClave("pepe", "")).isEqualTo("Escribe la contraseña nueva.");
    }

    @Test
    void losCorreosDicenParaQueEsElCodigoYQueHacerSiNoFueUno() {
        ReglasCodigosCorreo.Correo recuperar = ReglasCodigosCorreo.recuperarClave("La Mar", "Kenji", "admin", "048213");
        assertThat(recuperar.asunto()).contains("048213");
        assertThat(recuperar.cuerpo()).contains("«admin»", "La Mar", "048213", "15 minutos",
                "Si no lo pediste tú", "tu contraseña no cambia");

        ReglasCodigosCorreo.Correo confirmar = ReglasCodigosCorreo.confirmarCorreo("La Mar", "Kenji", "admin", "111222");
        assertThat(confirmar.cuerpo()).contains("111222", "Configuración > Seguridad", "no se va a guardar");

        // La hora va en hora de Lima: 15:30 UTC son las 10:30 en Lima.
        ReglasCodigosCorreo.Correo cambiada = ReglasCodigosCorreo.claveCambiada("La Mar", "Kenji", "admin",
                LocalDateTime.of(2026, 12, 18, 15, 30), true);
        assertThat(cambiada.cuerpo()).contains("18/12/2026 a las 10:30", "con un código que llegó a este correo",
                "se cerraron tus sesiones", "Si no fuiste tú");
        assertThat(ReglasCodigosCorreo.claveCambiada("La Mar", "Kenji", "admin", LocalDateTime.now(), false).cuerpo())
                .doesNotContain("con un código");
    }
}
