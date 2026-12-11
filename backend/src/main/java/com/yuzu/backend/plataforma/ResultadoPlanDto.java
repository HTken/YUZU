package com.yuzu.backend.plataforma;

import java.util.List;

/**
 * El plan guardado y lo que pasó con los cobros automáticos que quedaron con el precio anterior: cuántos se cancelaron
 * en Culqi y a qué restaurantes no se les pudo cancelar (se puede reintentar).
 */
public record ResultadoPlanDto(PlanDto plan, int cobrosCancelados, List<String> cobrosNoCancelados) {
}
