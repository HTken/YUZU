package com.yuzu.backend.opciones;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Qué grupos de opciones se ofrecen en cada plato. */
@Entity
@Table(name = "producto_grupos")
@IdClass(ProductoGrupo.Clave.class)
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProductoGrupo {

    @Id
    @Column(name = "producto_id")
    private Long productoId;

    @Id
    @Column(name = "grupo_id")
    private Long grupoId;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Clave implements Serializable {
        private Long productoId;
        private Long grupoId;
    }
}
