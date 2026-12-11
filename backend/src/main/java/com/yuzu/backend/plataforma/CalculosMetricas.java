package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Las cuentas de las métricas de YUZU, sin base de datos (para poder probarlas solas). Todas las fechas que entran son
 * de la base (UTC) y los meses se cuentan en hora de Lima.
 *
 * Decisiones del dueño (Mejora 11): los ingresos cuentan **por fecha de pago** (lo que entró cada mes, como en el
 * banco) y una **baja** es cuando un restaurante se suspende (por no pagar o desde la consola); si después paga o lo
 * reactivan, cuenta como **recuperado**.
 */
public final class CalculosMetricas {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final String TIPO_BAJA = "SUSPENDIDO";
    static final String TIPO_RECUPERADO = "REACTIVADO";
    /** El canal de los cobros automáticos de Culqi (los anota el webhook). */
    static final String CANAL_AUTOMATICO = "AUTOMATICO";

    private CalculosMetricas() {
    }

    public record Pago(LocalDateTime creadoEn, BigDecimal monto, String metodo, String registradoPor, Long planId) {
    }

    public record Evento(Long restauranteId, String tipo, LocalDateTime ocurridoEn) {
    }

    public record Alta(Long restauranteId, LocalDateTime creadoEn) {
    }

    /** Un mes de la serie: lo que entró, altas, bajas, recuperados y cuántos restaurantes quedaron activos. */
    public record Mes(YearMonth mes, BigDecimal ingresos, int pagos, int altas, int bajas, int recuperados,
                      int activosAlCierre, BigDecimal tasaBajas) {
    }

    /** El mes de Lima de una fecha de la base (UTC). */
    static YearMonth mesLima(LocalDateTime utc) {
        return YearMonth.from(utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA));
    }

    /** El primer instante del mes siguiente en hora de Lima, en UTC (para comparar con las fechas de la base). */
    static LocalDateTime finUtc(YearMonth mes) {
        return mes.plusMonths(1).atDay(1).atStartOfDay(LIMA).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    /**
     * La serie mes a mes, de {@code desde} a {@code hasta} (incluidos). "Activos al cierre" son los restaurantes que ya
     * existían a fin de mes y cuyo último evento hasta ese momento no es una baja (en gracia cuenta como activo: todavía
     * no se perdió). La tasa de bajas es bajas del mes / activos al empezar el mes (en %, con 1 decimal), o vacía si al
     * empezar no había ninguno.
     */
    public static List<Mes> serie(YearMonth desde, YearMonth hasta, List<Alta> altas, List<Evento> eventos,
                                  List<Pago> pagos) {
        Map<YearMonth, BigDecimal> ingresos = new HashMap<>();
        Map<YearMonth, Integer> cantidadPagos = new HashMap<>();
        for (Pago p : pagos) {
            YearMonth m = mesLima(p.creadoEn());
            ingresos.merge(m, p.monto(), BigDecimal::add);
            cantidadPagos.merge(m, 1, Integer::sum);
        }
        Map<YearMonth, Integer> altasPorMes = new HashMap<>();
        for (Alta a : altas) {
            altasPorMes.merge(mesLima(a.creadoEn()), 1, Integer::sum);
        }
        Map<YearMonth, Integer> bajas = new HashMap<>();
        Map<YearMonth, Integer> recuperados = new HashMap<>();
        for (Evento e : eventos) {
            if (TIPO_BAJA.equals(e.tipo())) {
                bajas.merge(mesLima(e.ocurridoEn()), 1, Integer::sum);
            } else if (TIPO_RECUPERADO.equals(e.tipo())) {
                recuperados.merge(mesLima(e.ocurridoEn()), 1, Integer::sum);
            }
        }
        List<Evento> ordenados = new ArrayList<>(eventos);
        ordenados.sort(Comparator.comparing(Evento::ocurridoEn));

        List<Mes> serie = new ArrayList<>();
        int activosAlInicio = activosAl(finUtc(desde.minusMonths(1)), altas, ordenados);
        for (YearMonth m = desde; !m.isAfter(hasta); m = m.plusMonths(1)) {
            int activos = activosAl(finUtc(m), altas, ordenados);
            int bajasMes = bajas.getOrDefault(m, 0);
            serie.add(new Mes(m, ingresos.getOrDefault(m, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP),
                    cantidadPagos.getOrDefault(m, 0), altasPorMes.getOrDefault(m, 0), bajasMes,
                    recuperados.getOrDefault(m, 0), activos, tasa(bajasMes, activosAlInicio)));
            activosAlInicio = activos;
        }
        return serie;
    }

    /** Cuántos restaurantes estaban activos justo antes de {@code momentoUtc}. */
    static int activosAl(LocalDateTime momentoUtc, List<Alta> altas, List<Evento> eventosOrdenados) {
        Map<Long, String> ultimo = new HashMap<>();
        for (Evento e : eventosOrdenados) {
            if (!e.ocurridoEn().isBefore(momentoUtc)) {
                break;
            }
            ultimo.put(e.restauranteId(), e.tipo());
        }
        int activos = 0;
        for (Alta a : altas) {
            if (a.creadoEn().isBefore(momentoUtc) && !TIPO_BAJA.equals(ultimo.get(a.restauranteId()))) {
                activos++;
            }
        }
        return activos;
    }

    /** Bajas / activos al empezar, en % con 1 decimal; vacío si no había activos (no se puede dividir entre 0). */
    static BigDecimal tasa(int bajas, int activosAlInicio) {
        if (activosAlInicio <= 0) {
            return null;
        }
        return BigDecimal.valueOf(bajas * 100L).divide(BigDecimal.valueOf(activosAlInicio), 1, RoundingMode.HALF_UP);
    }

    /** Cuánto subió o bajó (en %, con 1 decimal) respecto de antes; vacío si antes fue 0 (no se puede comparar). */
    static BigDecimal variacion(BigDecimal actual, BigDecimal anterior) {
        if (anterior == null || anterior.signum() == 0) {
            return null;
        }
        return actual.subtract(anterior).multiply(BigDecimal.valueOf(100))
                .divide(anterior, 1, RoundingMode.HALF_UP);
    }

    /**
     * Por dónde entró un pago: los cobros automáticos de Culqi (los anota el webhook) van aparte del resto, que se
     * agrupa por su método (TARJETA y YAPE pagados en línea desde Mi plan; EFECTIVO, TRANSFERENCIA, PLIN, YAPE u OTRO
     * anotados en la consola con "Renovar").
     */
    static String canal(String metodo, String registradoPor) {
        if (registradoPor != null && registradoPor.startsWith("webhook")) {
            return CANAL_AUTOMATICO;
        }
        return metodo == null ? "OTRO" : metodo;
    }
}
