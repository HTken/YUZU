package com.yuzu.backend.catalogo;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Reglas de "copiar la carta de otra sucursal" (Mejora 12), sin base de datos. Lo que ya existe en la sucursal (mismo
 * nombre, sin importar mayúsculas, tildes ni espacios de más) no se copia ni se cambia; lo que pasa del límite del
 * plan de la sucursal tampoco.
 */
public final class ReglasCopiaCarta {

    private ReglasCopiaCarta() {
    }

    /** "  Lomo  Saltado " y "lomo saltado" son el mismo plato; "Café" y "cafe", también. */
    public static String clave(String nombre) {
        if (nombre == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Cuántos activos más caben según el límite del plan (nunca negativo). */
    public static long cupo(long activosHoy, int limite) {
        return Math.max(0, limite - activosHoy);
    }

    /** El aviso de lo que no se copió, o null si se copió todo. */
    public static String aviso(int productosRepetidos, int productosSinCupo, int limiteProductos, int insumosSinCupo,
                               int limiteInsumos, int recetasIncompletas) {
        StringBuilder texto = new StringBuilder();
        if (productosRepetidos > 0) {
            texto.append(productosRepetidos == 1 ? "1 producto ya existía y no se cambió. "
                    : productosRepetidos + " productos ya existían y no se cambiaron. ");
        }
        if (productosSinCupo > 0) {
            texto.append(productosSinCupo == 1 ? "1 producto no se copió" : productosSinCupo + " productos no se copiaron")
                    .append(" porque el plan de esta sucursal permite hasta ").append(limiteProductos)
                    .append(" productos activos. ");
        }
        if (insumosSinCupo > 0) {
            texto.append(insumosSinCupo == 1 ? "1 insumo no se copió" : insumosSinCupo + " insumos no se copiaron")
                    .append(" porque el plan permite hasta ").append(limiteInsumos).append(" insumos activos. ");
        }
        if (recetasIncompletas > 0) {
            texto.append(recetasIncompletas == 1 ? "1 receta no se copió" : recetasIncompletas + " recetas no se copiaron")
                    .append(" porque a esta sucursal le faltan sus insumos. ");
        }
        String resultado = texto.toString().trim();
        return resultado.isEmpty() ? null : resultado;
    }
}
