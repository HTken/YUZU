package com.yuzu.backend.pedido;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Una mesa unida a una cuenta abierta que no es su mesa principal (por ejemplo, la Mesa 2 unida a la cuenta de la
 * Mesa 1). Solo existe mientras la cuenta está abierta; al cobrarla, anularla o separar la mesa, se borra.
 */
@Entity
@Table(name = "pedido_mesas_unidas")
@Getter
@Setter
public class MesaUnida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "mesa_id", nullable = false)
    private Long mesaId;

    @Column(name = "unida_en", nullable = false)
    private LocalDateTime unidaEn;
}
