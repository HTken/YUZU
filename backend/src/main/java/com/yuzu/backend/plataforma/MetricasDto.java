package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.util.List;

/** Las métricas del negocio YUZU para la consola (Mejora 11). Fechas en ISO (UTC); los meses, "2026-12" (Lima). */
public record MetricasDto(
        String generadoEn,
        Resumen resumen,
        List<Mes> meses,
        List<PorPlan> porPlan,
        List<PorCanal> porCanal,
        List<Baja> bajasRecientes,
        List<Vencimiento> vencenPronto) {

    /**
     * Cómo está hoy. "En prueba" = activos o en gracia que todavía no pagaron nunca. El ingreso mensual recurrente es lo
     * que suman cada mes los planes de los restaurantes activos o en gracia que ya pagaron alguna vez.
     */
    public record Resumen(
            int restaurantes,
            int activos,
            int enGracia,
            int suspendidos,
            int enPrueba,
            int clientesQuePagan,
            BigDecimal ingresoMensualRecurrente,
            int cobrosAutomaticos,
            BigDecimal ingresosMes,
            BigDecimal ingresosMesAnterior,
            BigDecimal variacionIngresos,
            int altasMes,
            int bajasMes,
            int recuperadosMes,
            BigDecimal tasaBajasMes,
            int vencenPronto,
            BigDecimal porCobrarPronto) {
    }

    public record Mes(String mes, BigDecimal ingresos, int pagos, int altas, int bajas, int recuperados,
                      int activosAlCierre, BigDecimal tasaBajas) {
    }

    public record PorPlan(Long id, String nombre, BigDecimal precioMensual, boolean aLaVenta, int restaurantesActivos,
                          int clientesQuePagan, BigDecimal ingresoMensualRecurrente, BigDecimal ingresosPeriodo) {
    }

    /** AUTOMATICO (cobro automático de Culqi), TARJETA, YAPE, EFECTIVO, TRANSFERENCIA, PLIN u OTRO. */
    public record PorCanal(String canal, BigDecimal monto, int pagos) {
    }

    public record Baja(Long restauranteId, String restaurante, String plan, String fecha, String detalle,
                       boolean aproximada, boolean recuperado, String estadoActual) {
    }

    /** Un restaurante que vence en los próximos 7 días o que ya está en gracia (dias negativo = ya venció). */
    public record Vencimiento(Long restauranteId, String restaurante, String plan, String venceEn, int dias,
                              String estado, boolean cobroAutomatico, BigDecimal monto) {
    }
}
