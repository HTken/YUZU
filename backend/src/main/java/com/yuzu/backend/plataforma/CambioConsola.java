package com.yuzu.backend.plataforma;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Algo que se cambió a mano desde la consola: qué, quién y cuándo. */
@Entity
@Table(name = "cambios_consola")
public class CambioConsola {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 300)
    private String detalle;

    @Column(name = "hecho_por", nullable = false, length = 60)
    private String hechoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    protected CambioConsola() {
    }

    CambioConsola(Long restauranteId, String detalle, String hechoPor, LocalDateTime creadoEn) {
        this.restauranteId = restauranteId;
        this.detalle = detalle.length() > 300 ? detalle.substring(0, 300) : detalle;
        this.hechoPor = hechoPor;
        this.creadoEn = creadoEn;
    }

    public String getDetalle() {
        return detalle;
    }

    public String getHechoPor() {
        return hechoPor;
    }

    public LocalDateTime getCreadoEn() {
        return creadoEn;
    }
}
