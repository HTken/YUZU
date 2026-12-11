package com.yuzu.backend.reserva;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Una reserva de mesa. La fecha y hora va en UTC; sus mesas (si tiene) están en {@link ReservaMesa}. */
@Entity
@Table(name = "reservas")
@Getter
@Setter
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false)
    private int personas;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 12)
    private String telefono;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(length = 200)
    private String nota;

    /** PENDIENTE, LLEGO, CANCELADA o NO_LLEGO (ver ReglasReservas). */
    @Column(nullable = false, length = 15)
    private String estado = ReglasReservas.PENDIENTE;

    /** La cuenta que se abrió cuando llegó el cliente. */
    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "llego_en")
    private LocalDateTime llegoEn;

    @Column(name = "creada_por", nullable = false, length = 150)
    private String creadaPor;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    @Column(name = "actualizada_por", length = 150)
    private String actualizadaPor;

    @Column(name = "actualizada_en")
    private LocalDateTime actualizadaEn;
}
