package com.yuzu.backend.impresion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Cómo sale un documento (comanda, precuenta o ticket) en un restaurante. */
@Entity
@Table(name = "formatos_impresion")
@Getter
@Setter
public class FormatoImpresion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 10)
    private String documento;

    @Column(name = "ancho_mm", nullable = false)
    private int anchoMm;

    @Column(nullable = false, length = 10)
    private String letra;

    @Column(nullable = false)
    private int copias;

    @Column(length = 40)
    private String titulo;

    @Column(length = 120)
    private String mensaje;

    /** Comanda: si sale sola al enviar a cocina. */
    @Column(nullable = false)
    private boolean automatica = true;

    /** Los datos que no se imprimen, separados por coma. */
    @Column(nullable = false, length = 600)
    private String ocultos = "";

    /** Secciones en grande o negrita, separadas por coma; null = los de fábrica. */
    @Column(length = 300)
    private String estilos;

    /** Porcentaje de IGV a desglosar; null = no se muestra. */
    @Column(precision = 4, scale = 1)
    private java.math.BigDecimal igv;
}
