package com.yuzu.backend.plataforma;

import java.math.BigDecimal;

/** Un pago de suscripción, como se ve en la consola. Las horas van en UTC; las fechas de vencimiento, sin hora. */
public record PagoConsolaDto(
        Long id,
        String creadoEn,
        Long planId,
        String plan,
        int meses,
        BigDecimal monto,
        String metodo,
        String referencia,
        String registradoPor,
        String venceAntes,
        String venceDespues,
        /** Lo registró alguien de YUZU a mano (no salió de Culqi). */
        boolean manual,
        /** Es el último pago válido y es manual: se puede corregir o anular. */
        boolean corregible,
        String anuladoEn,
        String anuladoPor,
        String motivoAnulacion,
        String corregidoEn,
        String corregidoPor) {
}
