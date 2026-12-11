package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.yuzu.backend.catalogo.ReglasCopiaCarta;

/**
 * Juntar los informes de varias sucursales en uno (Mejora 12), sin base de datos. Cada sucursal tiene su propia carta
 * e inventario, así que el mismo plato (o insumo) tiene un id distinto en cada una: se juntan por nombre (sin
 * importar mayúsculas ni tildes) y, los insumos, también por unidad.
 */
public final class CalculosSucursales {

    private CalculosSucursales() {
    }

    /** Lo cobrado con cada método de pago, sumado entre sucursales. */
    public static List<MetodoFila> juntarMetodos(List<MetodoFila> filas) {
        Map<String, MetodoFila> porMetodo = new LinkedHashMap<>();
        for (MetodoFila f : filas) {
            porMetodo.merge(f.metodo(), f,
                    (a, b) -> new MetodoFila(a.metodo(), a.total().add(b.total()), a.cuentas() + b.cuentas()));
        }
        return new ArrayList<>(porMetodo.values());
    }

    /** Lo vendido de cada plato, sumado entre sucursales por nombre (se queda con la categoría de la primera). */
    public static List<ProductoFila> juntarProductos(List<ProductoFila> filas) {
        Map<String, ProductoFila> porNombre = new LinkedHashMap<>();
        for (ProductoFila f : filas) {
            porNombre.merge(ReglasCopiaCarta.clave(f.nombre()), f,
                    (a, b) -> new ProductoFila(a.productoId(), a.nombre(), a.categoria(), a.cantidad() + b.cantidad(),
                            a.importe().add(b.importe())));
        }
        return new ArrayList<>(porNombre.values());
    }

    /** Lo que pasó con cada insumo, sumado entre sucursales por nombre y unidad, en el orden del informe. */
    public static List<InsumoPeriodoDto> juntarInsumos(List<InsumoPeriodoDto> insumos) {
        Map<String, InsumoPeriodoDto> porNombre = new LinkedHashMap<>();
        for (InsumoPeriodoDto i : insumos) {
            porNombre.merge(ReglasCopiaCarta.clave(i.nombre()) + "|" + i.unidad(), i,
                    (a, b) -> new InsumoPeriodoDto(a.insumoId(), a.nombre(), a.unidad(), a.consumo().add(b.consumo()),
                            a.merma().add(b.merma()), a.entradas().add(b.entradas()), a.compras().add(b.compras()),
                            a.faltante().add(b.faltante())));
        }
        List<InsumoPeriodoDto> resultado = new ArrayList<>(porNombre.values());
        resultado.sort(Comparator.comparing(InsumoPeriodoDto::consumo).reversed()
                .thenComparing(Comparator.comparing(InsumoPeriodoDto::merma).reversed())
                .thenComparing(Comparator.comparing(InsumoPeriodoDto::entradas).reversed())
                .thenComparing(InsumoPeriodoDto::nombre, String.CASE_INSENSITIVE_ORDER));
        return resultado;
    }

    /** Qué parte del total vendido del grupo hizo una sucursal (%, con 1 decimal); 0 si el grupo no vendió nada. */
    public static BigDecimal parte(BigDecimal total, BigDecimal totalGrupo) {
        if (totalGrupo == null || totalGrupo.signum() == 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return total.multiply(BigDecimal.valueOf(100)).divide(totalGrupo, 1, RoundingMode.HALF_UP);
    }
}
