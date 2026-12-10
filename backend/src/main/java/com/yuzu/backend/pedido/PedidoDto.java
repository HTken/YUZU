package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.cliente.ClienteEnCuentaDto;

/**
 * Una cuenta completa. Las fechas van en formato 2026-11-18T07:05:12Z (hora UTC). mesaId es la mesa principal;
 * mesasUnidas, las demás mesas que ocupa la cuenta (vacío si es una sola). cliente: el cliente frecuente de la
 * cuenta, o null.
 *
 * subtotal = lo pedido sin descuentos (sin contar lo anulado); descuentoItems = la suma de los descuentos de cada
 * plato; descuentoCuenta = el descuento a toda la cuenta (su regla va en descuentoTipo/descuentoValor);
 * total = lo que se cobra.
 */
public record PedidoDto(
        Long id,
        Long mesaId,
        String mesa,
        String salon,
        String estado,
        String mozo,
        String abiertoEn,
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
        int pendientes) {
}
