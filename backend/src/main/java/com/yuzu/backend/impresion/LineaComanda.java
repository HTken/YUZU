package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;

import com.yuzu.backend.opciones.OpcionElegida;

/**
 * Un plato de una comanda. categoria y categoriaOrden: para agruparlos en el papel; precio: el unitario (solo se
 * imprime si el formato lo pide). Las comandas guardadas antes no los traen (null).
 */
public record LineaComanda(int cantidad, String nombre, String nota, String categoria, Integer categoriaOrden,
                           BigDecimal precio, List<OpcionElegida> opciones) {
}
