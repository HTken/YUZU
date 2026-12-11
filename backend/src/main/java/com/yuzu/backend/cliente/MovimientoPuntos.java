package com.yuzu.backend.cliente;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Un cambio en los puntos de un cliente, con el saldo que quedó. Nunca se borra ni se modifica. */
@Entity
@Table(name = "cliente_puntos_movimientos")
@Getter
@Setter
public class MovimientoPuntos {

    public static final String GANADOS = "GANADOS";
    public static final String CANJEADOS = "CANJEADOS";
    public static final String AJUSTE = "AJUSTE";
    public static final String ANULACION = "ANULACION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    /** En qué sucursal pasó (los clientes son compartidos en un grupo de sucursales; ver Mejora 12). */
    @Column(name = "sucursal_id")
    private Long sucursalId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(nullable = false, length = 20)
    private String tipo;

    /** Con signo: positivo suma, negativo resta. */
    @Column(nullable = false)
    private int puntos;

    /** El saldo del cliente después de este movimiento. */
    @Column(nullable = false)
    private int saldo;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "numero_ticket")
    private Integer numeroTicket;

    @Column(length = 200)
    private String motivo;

    @Column(name = "registrado_por", nullable = false, length = 150)
    private String registradoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
