package com.yuzu.backend.soporte;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Una entrada de soporte al sistema de un cliente (V36). */
@Entity
@Table(name = "accesos_soporte")
@Getter
@Setter
public class AccesoSoporte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "administrador_id", nullable = false)
    private Long administradorId;

    @Column(name = "codigo_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String codigoHash;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "vence_en", nullable = false)
    private LocalDateTime venceEn;

    /** Cuándo se usó el código y se abrió la sesión. Null = todavía no (o venció sin usarse). */
    @Column(name = "entrado_en")
    private LocalDateTime entradoEn;
}
