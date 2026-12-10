package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Cómo funcionan los puntos en un restaurante. Si no tiene fila, se usan los valores por defecto. */
@Entity
@Table(name = "programa_puntos")
@Getter
@Setter
public class ProgramaPuntos {

    @Id
    @Column(name = "restaurante_id")
    private Long restauranteId;

    @Column(nullable = false)
    private boolean activo = true;

    /** Cuántos soles hay que pagar para ganar 1 punto. */
    @Column(name = "soles_por_punto", nullable = false, precision = 10, scale = 2)
    private BigDecimal solesPorPunto;

    /** Cuántos soles de descuento vale 1 punto. */
    @Column(name = "valor_punto", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorPunto;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn;
}
