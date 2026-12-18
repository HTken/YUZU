package com.yuzu.backend.auth;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Un código de 6 números que se mandó por correo (V31). Solo se guarda su huella, nunca el código. */
@Entity
@Table(name = "codigos_correo")
@Getter
@Setter
public class CodigoCorreo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReglasCodigosCorreo.Proposito proposito;

    /** A dónde se mandó. Al confirmar un correo nuevo, es el que se guarda en la cuenta. */
    @Column(nullable = false, length = 150)
    private String correo;

    @Column(nullable = false, length = 64)
    private String huella;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "vence_en", nullable = false)
    private LocalDateTime venceEn;

    @Column(nullable = false)
    private int intentos = 0;

    @Column(name = "usado_en")
    private LocalDateTime usadoEn;
}
