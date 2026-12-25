package com.yuzu.backend.catalogo;

public record CategoriaDto(
        Long id,
        String nombre,
        int orden,
        boolean activo,
        boolean pasaPorCocina,
        long areaId,
        int productos,
        int productosActivos) {

    public static CategoriaDto desde(Categoria c, int productos, int productosActivos) {
        return new CategoriaDto(c.getId(), c.getNombre(), c.getOrden(), c.isActivo(), c.isPasaPorCocina(),
                c.getAreaId() == null ? 0 : c.getAreaId(), productos,
                productosActivos);
    }
}
