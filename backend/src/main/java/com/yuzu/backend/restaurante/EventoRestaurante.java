package com.yuzu.backend.restaurante;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Algo que le pasó a un restaurante y que cuenta para las métricas de YUZU: una baja (suspendido) o que se recuperó. */
@Entity
@Table(name = "restaurante_eventos")
@Getter
@Setter
public class EventoRestaurante {

    public static final String SUSPENDIDO = "SUSPENDIDO";
    public static final String REACTIVADO = "REACTIVADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(length = 150)
    private String detalle;

    @Column(name = "ocurrido_en", nullable = false)
    private LocalDateTime ocurridoEn;

    @Column(nullable = false)
    private boolean aproximado;
}
