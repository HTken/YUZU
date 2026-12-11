package com.yuzu.backend.carta;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** "Llamar al mozo" (MOZO) o "Pedir la cuenta" (CUENTA) desde la carta de una mesa. Pendiente hasta que alguien atiende. */
@Entity
@Table(name = "llamadas_mesa")
@Getter
@Setter
public class LlamadaMesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "mesa_id", nullable = false)
    private Long mesaId;

    @Column(nullable = false, length = 10)
    private String tipo;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    @Column(name = "ultimo_aviso_en", nullable = false)
    private LocalDateTime ultimoAvisoEn;

    @Column(name = "atendida_en")
    private LocalDateTime atendidaEn;

    @Column(name = "atendida_por", length = 150)
    private String atendidaPor;
}
