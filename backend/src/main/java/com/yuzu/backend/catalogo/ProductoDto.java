package com.yuzu.backend.catalogo;

import java.util.List;
import java.math.BigDecimal;

public record ProductoDto(
        Long id,
        Long categoriaId,
        String categoria,
        String nombre,
        String descripcion,
        /** Lo que vale HOY (si cambia según el día). */
        BigDecimal precio,
        boolean activo,
        /** La ruta de su foto en la API (/api/fotos/...), o null si no tiene. */
        String foto,
        /** De lunes a domingo, o null si vale lo mismo todos los días. */
        List<BigDecimal> preciosDia) {

    public static ProductoDto desde(Producto p, String categoria, String foto) {
        return new ProductoDto(p.getId(), p.getCategoriaId(), categoria, p.getNombre(), p.getDescripcion(),
                ReglasPrecio.hoy(p), p.isActivo(), foto, p.getPreciosDia());
    }
}
