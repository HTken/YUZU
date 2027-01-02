package com.yuzu.backend.pago;

import java.math.BigDecimal;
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

@Entity
@Table(name = "pagos")
@Getter
@Setter
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Column(nullable = false)
    private int meses;

    @Column(nullable = false, length = 30)
    private String metodo;

    @Column(length = 100)
    private String referencia;

    @Column(name = "registrado_por", nullable = false, length = 60)
    private String registradoPor;

    @Column(name = "vence_antes", nullable = false)
    private LocalDate venceAntes;

    @Column(name = "vence_despues", nullable = false)
    private LocalDate venceDespues;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    // Correcciones desde la consola (V44). Un pago anulado no se borra y no cuenta como ingreso.
    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    @Column(name = "anulado_por", length = 60)
    private String anuladoPor;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    @Column(name = "referencia_anulada", length = 100)
    private String referenciaAnulada;

    @Column(name = "corregido_en")
    private LocalDateTime corregidoEn;

    @Column(name = "corregido_por", length = 60)
    private String corregidoPor;

    public LocalDateTime getAnuladoEn() {
        return anuladoEn;
    }

    public void setAnuladoEn(LocalDateTime anuladoEn) {
        this.anuladoEn = anuladoEn;
    }

    public String getAnuladoPor() {
        return anuladoPor;
    }

    public void setAnuladoPor(String anuladoPor) {
        this.anuladoPor = anuladoPor;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    public void setMotivoAnulacion(String motivoAnulacion) {
        this.motivoAnulacion = motivoAnulacion;
    }

    public String getReferenciaAnulada() {
        return referenciaAnulada;
    }

    public void setReferenciaAnulada(String referenciaAnulada) {
        this.referenciaAnulada = referenciaAnulada;
    }

    public LocalDateTime getCorregidoEn() {
        return corregidoEn;
    }

    public void setCorregidoEn(LocalDateTime corregidoEn) {
        this.corregidoEn = corregidoEn;
    }

    public String getCorregidoPor() {
        return corregidoPor;
    }

    public void setCorregidoPor(String corregidoPor) {
        this.corregidoPor = corregidoPor;
    }
}
