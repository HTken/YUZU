package com.yuzu.backend.pedido;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.yuzu.backend.opciones.OpcionElegida;
import com.yuzu.backend.opciones.OpcionesConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import lombok.Getter;
import lombok.Setter;

/**
 * DynamicUpdate: al guardar solo se actualiza lo que cambió. Así, cuando cocina marca un plato como listo
 * y el mozo lo marca como servido casi a la vez, uno no borra por accidente lo que escribió el otro.
 */
@Entity
@Table(name = "pedido_items")
@DynamicUpdate
@Getter
@Setter
public class PedidoItem {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String LISTO = "LISTO";
    public static final String SERVIDO = "SERVIDO";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "producto_id", nullable = false)
    private Long productoId;

    /** Copia del nombre del producto al momento de pedir. */
    @Column(nullable = false, length = 120)
    private String nombre;

    /** Copia del precio al momento de pedir. */
    @Column(name = "precio_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal precioUnitario;

    @Column(nullable = false)
    private int cantidad;

    @Column(length = 150)
    private String nota;

    /** Los toppings y opciones elegidos (V38). Su precio ya está sumado en precioUnitario. */
    @Convert(converter = OpcionesConverter.class)
    private List<OpcionElegida> opciones = new ArrayList<>();

    /** PENDIENTE (aún en la mesa), ENVIADO (en cocina), LISTO (listo para servir), SERVIDO o ANULADO. */
    @Column(nullable = false, length = 20)
    private String estado = "PENDIENTE";

    @Column(name = "enviado_en")
    private LocalDateTime enviadoEn;

    /** El área con la que se mandó (copia de la categoría al enviar); null es la Cocina. */
    @Column(name = "area_id")
    private Long areaId;

    /** false si la categoría del producto no pasa por cocina (por ejemplo, las bebidas). */
    @Column(name = "pasa_por_cocina", nullable = false)
    private boolean pasaPorCocina = true;

    @Column(name = "listo_en")
    private LocalDateTime listoEn;

    @Column(name = "servido_en")
    private LocalDateTime servidoEn;

    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    /** true si se anuló un plato que cocina tenía en pantalla y todavía no vio el aviso. */
    @Column(name = "aviso_cocina", nullable = false)
    private boolean avisoCocina = false;

    // Descuento a este plato (solo lo da el administrador). Se guarda la regla, no el monto (ver CalculosPedido).

    /** PORCENTAJE o MONTO; null si el plato no tiene descuento. */
    @Column(name = "descuento_tipo", length = 10)
    private String descuentoTipo;

    /** El porcentaje (10 = 10 %) o el monto en soles, según el tipo. */
    @Column(name = "descuento_valor", precision = 10, scale = 2)
    private BigDecimal descuentoValor;

    @Column(name = "descuento_motivo", length = 120)
    private String descuentoMotivo;

    /** Quién dio el descuento. */
    @Column(name = "descuento_por", length = 150)
    private String descuentoPor;
}
