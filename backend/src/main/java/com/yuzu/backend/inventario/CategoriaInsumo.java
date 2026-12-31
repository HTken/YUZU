package com.yuzu.backend.inventario;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Para ordenar los insumos: "Verduras", "Carnes", "Abarrotes"… */
@Entity
@Table(name = "categorias_insumo")
@Getter
@Setter
public class CategoriaInsumo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 40)
    private String nombre;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
