package com.yuzu.backend.carta;

import java.time.LocalDateTime;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** La foto de un plato, ya achicada y en JPG (ver ProcesadorFotos). La clave va en su enlace público. */
@Entity
@Table(name = "producto_fotos")
@Getter
@Setter
public class ProductoFoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "producto_id", nullable = false)
    private Long productoId;

    @Column(nullable = false, length = 32)
    private String clave;

    @Column(nullable = false, length = 30)
    private String tipo;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false)
    private byte[] datos;

    @Column(nullable = false)
    private int ancho;

    @Column(nullable = false)
    private int alto;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn;
}
