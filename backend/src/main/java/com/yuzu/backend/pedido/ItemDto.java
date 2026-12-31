package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.opciones.OpcionElegida;

/**
 * Un plato de la cuenta. subtotal = precio por cantidad, sin descuento. Si el plato tiene descuento, "descuento" es
 * el monto que se le quita (ya calculado) y descuentoTipo/descuentoValor la regla (PORCENTAJE 10 = 10 %).
 */
public record ItemDto(
        Long id,
        Long productoId,
        String nombre,
        BigDecimal precioUnitario,
        int cantidad,
        String nota,
        String estado,
        BigDecimal subtotal,
        BigDecimal descuento,
        String descuentoTipo,
        BigDecimal descuentoValor,
        String descuentoMotivo,
        String descuentoPor,
        /** Toppings y opciones (su precio ya está en precioUnitario). */
        List<OpcionElegida> opciones) {

    public static ItemDto desde(PedidoItem i) {
        return new ItemDto(i.getId(), i.getProductoId(), i.getNombre(), i.getPrecioUnitario(), i.getCantidad(),
                i.getNota(), i.getEstado(), CalculosPedido.importe(i), CalculosPedido.descuentoItem(i),
                i.getDescuentoTipo(), i.getDescuentoValor(), i.getDescuentoMotivo(), i.getDescuentoPor(),
                i.getOpciones());
    }
}
