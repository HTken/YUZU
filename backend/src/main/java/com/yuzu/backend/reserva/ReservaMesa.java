package com.yuzu.backend.reserva;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Una mesa elegida para una reserva. La de orden 0 es la principal (ahí se abre la cuenta al llegar). */
@Entity
@Table(name = "reserva_mesas")
@Getter
@Setter
public class ReservaMesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "reserva_id", nullable = false)
    private Long reservaId;

    @Column(name = "mesa_id", nullable = false)
    private Long mesaId;

    @Column(nullable = false)
    private int orden;
}
