package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.cliente.ClienteEnCuentaDto;

/**
 * Una cuenta completa. Las fechas van en formato 2026-11-18T07:05:12Z (hora UTC). mesaId es la mesa principal;
 * mesasUnidas, las demás mesas que ocupa la cuenta (vacío si es una sola). cliente: el cliente frecuente de la
 * cuenta, o null. tipo: MESA, PARA_LLEVAR o DELIVERY; etiqueta: cómo se llama en pantalla ("Mesa 1",
 * "Delivery N.° 12"); entrega: los datos de un pedido para llevar o delivery (null en los de mesa, que tampoco
 * tienen mesaId). total incluye el costo de envío.
 *
 * subtotal = lo pedido sin descuentos (sin contar lo anulado); descuentoItems = la suma de los descuentos de cada
 * plato; descuentoCuenta = el descuento a toda la cuenta (su regla va en descuentoTipo/descuentoValor);
 * total = lo que se cobra. precuenta: cuándo y quién la sacó (la mesa está "Por cobrar"), o null.
 */
public record PedidoDto(
        Long id,
        Long mesaId,
        String mesa,
        String salon,
        String estado,
        String mozo,
        String abiertoEn,
        String tipo,
        String etiqueta,
        EntregaDto entrega,
        List<MesaUnidaDto> mesasUnidas,
        ClienteEnCuentaDto cliente,
        List<ItemDto> items,
        BigDecimal subtotal,
        BigDecimal descuentoItems,
        BigDecimal descuentoCuenta,
        String descuentoTipo,
        BigDecimal descuentoValor,
        String descuentoMotivo,
        String descuentoPor,
        BigDecimal total,
        int pendientes,
        PrecuentaEstadoDto precuenta) {
}
