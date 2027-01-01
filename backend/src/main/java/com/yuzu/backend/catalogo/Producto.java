package com.yuzu.backend.catalogo;

import java.util.List;
import jakarta.persistence.Convert;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "productos")
@Getter
@Setter
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 300)
    private String descripcion;

    /** El precio de todos los días; si cambia según el día, el del lunes (ver ReglasPrecio). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    /** De lunes a domingo; null = el mismo precio todos los días (V42). */
    @Convert(converter = PreciosDiaConverter.class)
    @Column(name = "precios_dia", length = 100)
    private List<BigDecimal> preciosDia;

    @Column(nullable = false)
    private boolean activo = true;

    /** "Descontar inventario al vender" (V40). Apagado, la receta solo sirve para ver su costo. */
    @Column(name = "descuenta_inventario", nullable = false)
    private boolean descuentaInventario = true;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;
}
