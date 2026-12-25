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
 * Algo que se mandó a imprimir: una comanda, el aviso de un plato anulado o una precuenta. El contenido (JSON) queda
 * como estaba al crearlo, así una reimpresión sale igual. La saca el equipo que tenga la impresora ("tomada").
 */
@Entity
@Table(name = "impresiones")
@Getter
@Setter
public class Impresion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    /** COMANDA, ANULACION o PRECUENTA. */
    @Column(nullable = false, length = 10)
    private String tipo;

    /** El área de la comanda; null es la Cocina (y siempre null en una precuenta). */
    @Column(name = "area_id")
    private Long areaId;

    /** El número de comanda del día (solo en las comandas). */
    private Integer numero;

    /** true si es una reimpresión pedida a propósito. */
    @Column(nullable = false)
    private boolean copia = false;

    /** En una comanda: el momento del envío, el mismo que quedó en sus platos. */
    @Column(name = "enviado_en")
    private LocalDateTime enviadoEn;

    @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
    private String contenido;

    @Column(name = "creado_por", nullable = false, length = 150)
    private String creadoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "tomada_en")
    private LocalDateTime tomadaEn;
}
