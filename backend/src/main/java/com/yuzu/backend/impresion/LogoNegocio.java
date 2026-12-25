package com.yuzu.backend.impresion;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** El logo del local (un JPG chico) para la precuenta y el ticket. La clave es el propio restaurante. */
@Entity
@Table(name = "logos_negocio")
@Getter
@Setter
public class LogoNegocio {

    @Id
    @Column(name = "restaurante_id")
    private Long restauranteId;

    @Column(nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] datos;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn;
}
