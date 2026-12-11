package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.util.List;

/**
 * Las ventas de un periodo. "ventas" son las cuentas cobradas y no anuladas; "cuentasAnuladas" las que se
 * anularon sin cobrarse; "ventasAnuladas" las que se cobraron y luego se anularon (no suman en el total).
 * Todo se cuenta por día de Lima.
 *
 * total = lo cobrado, ya con descuentos. descuentos = lo descontado en esas ventas (total + descuentos = lo que se
 * habría cobrado sin descuentos, y es lo que suman los productos vendidos). propinas = aparte, no son venta.
 *
 * porSucursal: en el informe de todas las sucursales (Mejora 12), lo de cada una; vacío en el de una sola.
 */
public record InformeVentasDto(
        String desde,
        String hasta,
        int dias,
        int ventas,
        BigDecimal total,
        BigDecimal ticketPromedio,
        BigDecimal descuentos,
        BigDecimal propinas,
        int cuentasAnuladas,
        int ventasAnuladas,
        List<VentaDiaDto> porDia,
        List<MetodoPagoDto> porMetodo,
        List<ProductoVendidoDto> productos,
        List<VentasSucursalDto> porSucursal) {
}
