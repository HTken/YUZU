package com.yuzu.backend.inventario;

import java.math.BigDecimal;
import java.util.List;

/** La parte de costos de la ficha de un insumo. */
public record FichaCostoDto(
        String presentacion,
        /** Cuánto trae y cuánto costó lo que vale hoy; null si todavía no tiene costo. */
        BigDecimal cantidad,
        BigDecimal total,
        /** "FICHA" (lo escrito a mano), "COMPRA" (última compra o entrada con precio) o null. */
        String origen,
        BigDecimal mermaPct,
        Long proveedorId,
        UltimaCompra ultimaCompra,
        List<EnReceta> recetas) {

    public record UltimaCompra(String fecha, String tipoComprobante, String numeroComprobante, String proveedor) {
    }

    public record EnReceta(Long productoId, String producto, BigDecimal cantidad) {
    }
}
