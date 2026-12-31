package com.yuzu.backend.opciones;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Un grupo de opciones ("Extras", "Tamaño") de un restaurante. */
@Entity
@Table(name = "grupos_opciones")
@Getter
@Setter
public class GrupoOpciones {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 40)
    private String nombre;

    @Column(nullable = false)
    private int minimo;

    @Column(nullable = false)
    private int maximo = 1;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
