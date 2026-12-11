package com.yuzu.backend.pago;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** La tarjeta guardada y la suscripción de Culqi que cobra el plan solo, cada mes. */
@Entity
@Table(name = "culqi_suscripciones")
@Getter
@Setter
public class CulqiSuscripcion {

    /** Se canceló porque cambió el precio de su plan: hay que pedirle que lo active de nuevo. */
    public static final String MOTIVO_CAMBIO_PRECIO = "CAMBIO_PRECIO";
    /** Se canceló porque el restaurante pasó a otro plan (con otro precio). */
    public static final String MOTIVO_CAMBIO_PLAN = "CAMBIO_PLAN";
    /** Lo canceló el propio restaurante desde "Mi plan". */
    public static final String MOTIVO_RESTAURANTE = "RESTAURANTE";
    /** Lo canceló Culqi (llegó el aviso por webhook). */
    public static final String MOTIVO_CULQI = "CULQI";

    @Id
    @Column(name = "restaurante_id")
    private Long restauranteId;

    @Column(name = "culqi_customer_id", nullable = false, length = 40)
    private String culqiCustomerId;

    @Column(name = "culqi_card_id", nullable = false, length = 40)
    private String culqiCardId;

    @Column(name = "marca_tarjeta", length = 30)
    private String marcaTarjeta;

    @Column(name = "ultimos_cuatro", length = 4)
    private String ultimosCuatro;

    @Column(name = "culqi_plan_id", nullable = false, length = 40)
    private String culqiPlanId;

    @Column(name = "culqi_suscripcion_id", nullable = false, length = 40)
    private String culqiSuscripcionId;

    @Column(nullable = false)
    private boolean activa = true;

    /** El monto mensual con que se activó (lo que Culqi cobra cada mes). */
    @Column(name = "monto", precision = 10, scale = 2)
    private BigDecimal monto;

    /** Por qué se canceló: CAMBIO_PRECIO, CAMBIO_PLAN, RESTAURANTE o CULQI (ver ReglasCulqiSuscripcion). */
    @Column(name = "cancelada_motivo", length = 20)
    private String canceladaMotivo;

    @Column(name = "cancelada_en")
    private LocalDateTime canceladaEn;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    @Column(name = "actualizado_en", insertable = false, updatable = false)
    private LocalDateTime actualizadoEn;
}
