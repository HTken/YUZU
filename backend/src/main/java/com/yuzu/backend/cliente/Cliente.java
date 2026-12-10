package com.yuzu.backend.cliente;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Un cliente frecuente del restaurante. Se identifica por su DNI, que no se repite dentro del restaurante. */
@Entity
@Table(name = "clientes")
@Getter
@Setter
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    /** 8 números. */
    @Column(nullable = false, length = 8)
    private String dni;

    @Column(nullable = false, length = 120)
    private String nombre;

    /** 9 números, empieza con 9. Opcional. */
    @Column(length = 9)
    private String celular;

    @Column(length = 150)
    private String correo;

    private LocalDate cumpleanos;

    /** Alergias, preferencias, lo que convenga recordar. */
    @Column(length = 300)
    private String notas;

    /** Saldo de puntos. Puede quedar negativo si se anula una venta cuyos puntos ya se usaron. */
    @Column(nullable = false)
    private int puntos = 0;

    @Column(name = "creado_por", nullable = false, length = 150)
    private String creadoPor;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn;
}
