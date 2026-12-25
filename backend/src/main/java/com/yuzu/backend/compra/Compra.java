package com.yuzu.backend.compra;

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

/** Una compra a un proveedor (lo que llegó, con su comprobante). Ver ReglasCompras. */
@Entity
@Table(name = "compras")
@Getter
@Setter
public class Compra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(name = "proveedor_id", nullable = false)
    private Long proveedorId;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(name = "tipo_comprobante", nullable = false, length = 10)
    private String tipoComprobante;

    @Column(name = "numero_comprobante", length = 30)
    private String numeroComprobante;

    @Column(nullable = false, length = 10)
    private String condicion;

    @Column(name = "vence_en")
    private LocalDate venceEn;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal pagado = BigDecimal.ZERO;

    @Column(nullable = false, length = 10)
    private String estado = ReglasCompras.REGISTRADA;

    /** Descuento del comprobante, ya restado del total. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento = BigDecimal.ZERO;

    /** INCLUIDO, SUMADO o EXONERADO; null en las compras de antes. */
    @Column(name = "igv_modo", length = 10)
    private String igvModo;

    /** false: sus precios no se usan como "último precio" (por ejemplo, una compra de emergencia más cara). */
    @Column(name = "actualiza_precio", nullable = false)
    private boolean actualizaPrecio = true;

    @Column(length = 200)
    private String nota;

    @Column(name = "registrada_por", nullable = false, length = 150)
    private String registradaPor;

    @Column(name = "registrada_en", nullable = false)
    private LocalDateTime registradaEn;

    @Column(name = "anulada_por", length = 150)
    private String anuladaPor;

    @Column(name = "anulada_en")
    private LocalDateTime anuladaEn;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    public BigDecimal saldo() {
        return total.subtract(pagado);
    }
}
