package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculosMetricasTest {

    private static LocalDateTime utc(String texto) {
        return LocalDateTime.parse(texto);
    }

    private static CalculosMetricas.Pago pago(String cuando, String monto) {
        return new CalculosMetricas.Pago(utc(cuando), new BigDecimal(monto), "EFECTIVO", "superadmin", 1L);
    }

    @Test
    void elMesSeCuentaEnHoraDeLima() {
        // 1 de diciembre a las 3:00 UTC todavía es 30 de noviembre a las 22:00 en Lima.
        assertThat(CalculosMetricas.mesLima(utc("2026-12-01T03:00:00"))).isEqualTo(YearMonth.of(2026, 11));
        assertThat(CalculosMetricas.mesLima(utc("2026-12-01T05:00:00"))).isEqualTo(YearMonth.of(2026, 12));
        assertThat(CalculosMetricas.finUtc(YearMonth.of(2026, 11))).isEqualTo(utc("2026-12-01T05:00:00"));
    }

    @Test
    void losIngresosCuentanPorFechaDePago() {
        // Un pago de 12 meses suma entero en el mes en que entró.
        List<CalculosMetricas.Mes> serie = CalculosMetricas.serie(YearMonth.of(2026, 10), YearMonth.of(2026, 12),
                List.of(), List.of(), List.of(pago("2026-10-10T15:00:00", "1548.00"), pago("2026-12-02T15:00:00",
                        "129.00"), pago("2026-12-20T15:00:00", "59.00"), pago("2026-09-30T15:00:00", "999.00")));
        assertThat(serie).extracting(CalculosMetricas.Mes::mes)
                .containsExactly(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12));
        assertThat(serie).extracting(m -> m.ingresos().toPlainString()).containsExactly("1548.00", "0.00", "188.00");
        assertThat(serie).extracting(CalculosMetricas.Mes::pagos).containsExactly(1, 0, 2);
    }

    @Test
    void altasBajasRecuperadosYActivosAlCierre() {
        List<CalculosMetricas.Alta> altas = List.of(
                new CalculosMetricas.Alta(1L, utc("2026-09-05T15:00:00")),
                new CalculosMetricas.Alta(2L, utc("2026-09-20T15:00:00")),
                new CalculosMetricas.Alta(3L, utc("2026-10-03T15:00:00")),
                new CalculosMetricas.Alta(4L, utc("2026-11-15T15:00:00")));
        List<CalculosMetricas.Evento> eventos = List.of(
                // El 2 se suspende en octubre y se recupera en noviembre; el 3 se suspende en noviembre.
                new CalculosMetricas.Evento(2L, "SUSPENDIDO", utc("2026-10-20T15:00:00")),
                new CalculosMetricas.Evento(2L, "REACTIVADO", utc("2026-11-02T15:00:00")),
                new CalculosMetricas.Evento(3L, "SUSPENDIDO", utc("2026-11-25T15:00:00")));
        List<CalculosMetricas.Mes> serie = CalculosMetricas.serie(YearMonth.of(2026, 10), YearMonth.of(2026, 11),
                altas, eventos, List.of());
        CalculosMetricas.Mes octubre = serie.get(0);
        CalculosMetricas.Mes noviembre = serie.get(1);
        assertThat(octubre.altas()).isEqualTo(1);
        assertThat(octubre.bajas()).isEqualTo(1);
        assertThat(octubre.activosAlCierre()).isEqualTo(2); // 1 y 3 (el 2 se suspendió)
        assertThat(octubre.tasaBajas()).isEqualByComparingTo("50.0"); // 1 baja de 2 activos al empezar octubre
        assertThat(noviembre.altas()).isEqualTo(1);
        assertThat(noviembre.bajas()).isEqualTo(1);
        assertThat(noviembre.recuperados()).isEqualTo(1);
        assertThat(noviembre.activosAlCierre()).isEqualTo(3); // 1, 2 (recuperado) y 4; el 3 se suspendió
        assertThat(noviembre.tasaBajas()).isEqualByComparingTo("50.0"); // 1 baja de 2 activos al empezar noviembre
    }

    @Test
    void sinActivosAlEmpezarNoHayTasaDeBajas() {
        List<CalculosMetricas.Mes> serie = CalculosMetricas.serie(YearMonth.of(2026, 12), YearMonth.of(2026, 12),
                List.of(new CalculosMetricas.Alta(1L, utc("2026-12-05T15:00:00"))), List.of(), List.of());
        assertThat(serie.get(0).tasaBajas()).isNull();
        assertThat(serie.get(0).activosAlCierre()).isEqualTo(1);
    }

    @Test
    void laVariacionDeIngresosYSiNoHayConQueCompararNoInventaUnPorcentaje() {
        assertThat(CalculosMetricas.variacion(new BigDecimal("150"), new BigDecimal("120"))).isEqualByComparingTo("25.0");
        assertThat(CalculosMetricas.variacion(new BigDecimal("90"), new BigDecimal("120"))).isEqualByComparingTo("-25.0");
        assertThat(CalculosMetricas.variacion(new BigDecimal("90"), BigDecimal.ZERO)).isNull();
    }

    @Test
    void elCobroAutomaticoVaAparteDeLosDemasPagos() {
        assertThat(CalculosMetricas.canal("TARJETA", "webhook:culqi")).isEqualTo("AUTOMATICO");
        assertThat(CalculosMetricas.canal("TARJETA", "admin")).isEqualTo("TARJETA");
        assertThat(CalculosMetricas.canal("YAPE", "superadmin")).isEqualTo("YAPE");
        assertThat(CalculosMetricas.canal(null, "superadmin")).isEqualTo("OTRO");
    }
}
