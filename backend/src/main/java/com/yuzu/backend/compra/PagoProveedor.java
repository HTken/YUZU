package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Un pago (o abono) de una compra. Si salió de la caja, guarda el egreso que dejó ahí. */
@Entity
@Table(name = "pagos_proveedor")
@Getter
@Setter
public class PagoProveedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "compra_id", nullable = false)
    private Long compraId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(nullable = false, length = 20)
    private String metodo;

    @Column(name = "de_caja", nullable = false)
    private boolean deCaja;

    @Column(name = "caja_movimiento_id")
    private Long cajaMovimientoId;

    @Column(length = 150)
    private String nota;

    @Column(name = "registrado_por", nullable = false, length = 150)
    private String registradoPor;

    @Column(name = "registrado_en", nullable = false)
    private LocalDateTime registradoEn;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "anulado_por", length = 150)
    private String anuladoPor;

    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;
}
