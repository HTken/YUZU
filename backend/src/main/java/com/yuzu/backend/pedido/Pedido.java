package com.yuzu.backend.pedido;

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

/** Cuenta de una mesa. Las fechas se guardan en hora UTC y se envían al navegador con la "Z" al final. */
@Entity
@Table(name = "pedidos")
@Getter
@Setter
public class Pedido {

    public static final String ABIERTO = "ABIERTO";
    public static final String ANULADO = "ANULADO";
    public static final String PAGADO = "PAGADO";
    /** Se juntó con la cuenta de otra mesa: sus platos pasaron a esa cuenta. No es venta ni anulación. */
    public static final String UNIDA = "UNIDA";

    // Tipos de pedido: en una mesa, para llevar o delivery.
    public static final String MESA = "MESA";
    public static final String PARA_LLEVAR = "PARA_LLEVAR";
    public static final String DELIVERY = "DELIVERY";

    // Etapas de un pedido para llevar o delivery (los de mesa no tienen etapa).
    public static final String EN_PREPARACION = "EN_PREPARACION";
    public static final String LISTO = "LISTO";
    public static final String EN_CAMINO = "EN_CAMINO";
    public static final String ENTREGADO = "ENTREGADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    /** La mesa (principal) de la cuenta. Los pedidos para llevar y delivery no tienen mesa. */
    @Column(name = "mesa_id")
    private Long mesaId;

    /** MESA, PARA_LLEVAR o DELIVERY. */
    @Column(nullable = false, length = 15)
    private String tipo = MESA;

    /** ABIERTO, PAGADO, ANULADO o UNIDA. Solo la cuenta ABIERTA ocupa la mesa. */
    @Column(nullable = false, length = 20)
    private String estado = "ABIERTO";

    @Column(nullable = false, length = 150)
    private String mozo;

    /** El usuario que abrió la cuenta (null en las cuentas de antes de la V22). Recibe el aviso de platos listos. */
    @Column(name = "mozo_id")
    private Long mozoId;

    @Column(name = "abierto_en", nullable = false)
    private LocalDateTime abiertoEn;

    @Column(name = "cerrado_en")
    private LocalDateTime cerradoEn;

    // Datos del cobro (solo las cuentas PAGADO los tienen).

    /** Turno de caja en el que se cobró. */
    @Column(name = "turno_id")
    private Long turnoId;

    /** Número correlativo del restaurante: 1, 2, 3... */
    @Column(name = "numero_ticket")
    private Integer numeroTicket;

    @Column(name = "total_cobrado", precision = 10, scale = 2)
    private BigDecimal totalCobrado;

    @Column(name = "cobrado_por", length = 150)
    private String cobradoPor;

    /** Quién anuló la cuenta sin haberla cobrado (V34; null en las anteriores). */
    @Column(name = "anulado_por", length = 150)
    private String anuladoPor;

    // Datos de la anulación de una venta ya cobrada (solo si pasó de PAGADO a ANULADO). La cuenta conserva su
    // ticket, su turno y su total; con ticket y estado ANULADO se sabe que se cobró y luego se anuló.

    @Column(name = "anulado_cobro_por", length = 150)
    private String anuladoCobroPor;

    @Column(name = "anulado_cobro_en")
    private LocalDateTime anuladoCobroEn;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    // Descuento a toda la cuenta (solo lo da el administrador). Se guarda la regla, no el monto: el monto se
    // calcula con lo que hay en la cuenta (ver CalculosPedido). Sin descuento, el tipo es null.

    /** PORCENTAJE o MONTO; null si la cuenta no tiene descuento. */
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

    /** Todo lo descontado (platos + cuenta), fijado al cobrar. 0 si no hubo descuentos o si no se cobró. */
    @Column(name = "descuento_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal descuentoTotal = BigDecimal.ZERO;

    /** Propina dejada al cobrar. Va aparte del total cobrado: no es venta. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal propina = BigDecimal.ZERO;

    /** Con qué se pagó la propina (EFECTIVO, YAPE, PLIN, TARJETA); null si no hubo propina. */
    @Column(name = "propina_metodo", length = 20)
    private String propinaMetodo;

    // Cliente frecuente de la cuenta (opcional) y sus puntos, fijados al cobrar.

    @Column(name = "cliente_id")
    private Long clienteId;

    /** Puntos que ganó el cliente con esta venta. */
    @Column(name = "puntos_ganados", nullable = false)
    private int puntosGanados = 0;

    /** Puntos que canjeó en esta venta. */
    @Column(name = "puntos_canjeados", nullable = false)
    private int puntosCanjeados = 0;

    /** Lo que descontaron esos puntos (también está sumado en descuentoTotal). */
    @Column(name = "descuento_puntos", nullable = false, precision = 10, scale = 2)
    private BigDecimal descuentoPuntos = BigDecimal.ZERO;

    // Para llevar y delivery.

    /** El número para llamar el pedido; empieza en 1 cada día. */
    @Column(name = "numero_orden")
    private Integer numeroOrden;

    /** EN_PREPARACION, LISTO, EN_CAMINO (solo delivery) o ENTREGADO; null en los de mesa. */
    @Column(length = 20)
    private String etapa;

    @Column(name = "contacto_nombre", length = 120)
    private String contactoNombre;

    @Column(name = "contacto_telefono", length = 15)
    private String contactoTelefono;

    @Column(length = 200)
    private String direccion;

    @Column(length = 200)
    private String referencia;

    /** Enlace de Google o Apple Maps, o "lat,lng", que mandó el cliente (V45). */
    @Column(length = 1000)
    private String ubicacion;

    /** Lo que cobra el delivery por el envío. Suma al total de la cuenta. */
    @Column(name = "costo_envio", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoEnvio = BigDecimal.ZERO;

    /** Si paga en efectivo al recibir: con cuánto paga, para llevar el vuelto. */
    @Column(name = "paga_con", precision = 10, scale = 2)
    private BigDecimal pagaCon;

    @Column(length = 120)
    private String repartidor;

    /** Por ejemplo "Recoge a las 8 pm" o "Tocar el timbre 2 veces". */
    @Column(name = "nota_entrega", length = 200)
    private String notaEntrega;

    @Column(name = "listo_en")
    private LocalDateTime listoEn;

    @Column(name = "en_camino_en")
    private LocalDateTime enCaminoEn;

    @Column(name = "entregado_en")
    private LocalDateTime entregadoEn;

    /** Cuándo se sacó la precuenta (la mesa se ve "Por cobrar"); null si no, o si la cuenta cambió después. */
    @Column(name = "precuenta_en")
    private LocalDateTime precuentaEn;

    @Column(name = "precuenta_por", length = 150)
    private String precuentaPor;

    /** Cuántas precuentas se sacaron desde el último cambio: desde la segunda salen como copia. */
    @Column(name = "precuenta_veces", nullable = false)
    private int precuentaVeces = 0;

    /** La cuenta cambió: la precuenta que se entregó ya no vale. */
    public void quitarPrecuenta() {
        precuentaEn = null;
        precuentaPor = null;
        precuentaVeces = 0;
    }

    /** Es para llevar o delivery (no es de una mesa). */
    public boolean esSinMesa() {
        return !MESA.equals(tipo);
    }

    public String getUbicacion() {
        return ubicacion;
    }

    public void setUbicacion(String ubicacion) {
        this.ubicacion = ubicacion;
    }
}
