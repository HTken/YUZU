package com.yuzu.backend.impresion;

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
 * Un área donde se preparan cosas además de la Cocina (por ejemplo "Bar" o "Parrilla"). Cada categoría de la carta
 * dice a qué área va, y cada área recibe su propia comanda. La Cocina no tiene fila: es "sin área".
 */
@Entity
@Table(name = "areas_preparacion")
@Getter
@Setter
public class AreaPreparacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 30)
    private String nombre;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
