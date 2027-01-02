package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReglasCorreccionesTest {

    private static final LocalDate HOY = LocalDate.of(2027, 1, 10);

    @Test
    void elWhatsappQuedaConCodigoDePaisYSoloCifras() {
        assertThat(ReglasCorrecciones.whatsapp("987 654 321")).isEqualTo("51987654321");
        assertThat(ReglasCorrecciones.whatsapp("+51 987-654-321")).isEqualTo("51987654321");
        assertThat(ReglasCorrecciones.whatsapp("  ")).isNull();
        assertThat(ReglasCorrecciones.whatsapp(null)).isNull();
        for (String malo : new String[] { "12345", "887654321", "98765432a", "1234567890123456" }) {
            assertThatThrownBy(() -> ReglasCorrecciones.whatsapp(malo)).as(malo)
                    .isInstanceOf(ResponseStatusException.class);
        }
    }

    @Test
    void elEstadoSigueALaFechaSinReactivarAQuienSuspendieronAMano() {
        // La fecha pasa al pasado.
        assertThat(estado("ACTIVO", 30, -1)).isEqualTo("EN_GRACIA");
        assertThat(estado("ACTIVO", 30, -10)).isEqualTo("SUSPENDIDO");
        // Se le da más tiempo a quien estaba vencido.
        assertThat(estado("SUSPENDIDO", -10, 20)).isEqualTo("ACTIVO");
        assertThat(estado("EN_GRACIA", -1, 20)).isEqualTo("ACTIVO");
        // Suspendido a mano: todavía no le tocaba vencer.
        assertThat(estado("SUSPENDIDO", 20, 40)).isEqualTo("SUSPENDIDO");
        // Sin cambio de fecha no cambia nada.
        assertThat(estado("SUSPENDIDO", 5, 5)).isEqualTo("SUSPENDIDO");
    }

    @Test
    void losMesesSeCuentanDesdeElVencimientoODesdeElDiaDelPago() {
        assertThat(ReglasCorrecciones.vencimiento(HOY.plusDays(5), HOY, 2)).isEqualTo(HOY.plusDays(5).plusMonths(2));
        assertThat(ReglasCorrecciones.vencimiento(HOY.minusDays(30), HOY, 1)).isEqualTo(HOY.plusMonths(1));
    }

    private static String estado(String antes, int diasAntes, int diasDespues) {
        return ReglasCorrecciones.estadoTras(antes, HOY.plusDays(diasAntes), HOY.plusDays(diasDespues), HOY, 3);
    }
}
