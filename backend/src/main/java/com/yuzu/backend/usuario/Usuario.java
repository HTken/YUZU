package com.yuzu.backend.usuario;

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
@Table(name = "usuarios")
@Getter
@Setter
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurante_id", nullable = false)
    private Long restauranteId;

    @Column(nullable = false, length = 60)
    private String usuario;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(length = 150)
    private String email;

    @Column(name = "clave_hash", nullable = false, length = 100)
    private String claveHash;

    @Column(nullable = false, length = 20)
    private String rol;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos = 0;

    @Column(name = "bloqueado_hasta")
    private LocalDateTime bloqueadoHasta;

    /** Secreto en Base32 de la app autenticadora (TOTP). Null = el usuario no activó el 2FA. */
    @Column(name = "totp_secret", length = 64)
    private String totpSecret;

    /** Si el soporte de YUZU le quitó el 2FA desde la consola (perdió el celular): cuándo y quién. */
    @Column(name = "dos_factores_quitado_en")
    private LocalDateTime dosFactoresQuitadoEn;

    @Column(name = "dos_factores_quitado_por", length = 60)
    private String dosFactoresQuitadoPor;

    /** Si es administrador y puede entrar con esta misma cuenta a todas las sucursales del grupo (el dueño). */
    @Column(name = "todas_las_sucursales", nullable = false)
    private boolean todasLasSucursales = false;

    /** Cuándo confirmó que el correo es suyo, con el código que le llegó (V31). Null = sin confirmar. */
    @Column(name = "email_confirmado_en")
    private LocalDateTime emailConfirmadoEn;

    /** Sube en 1 cada vez que cambia la contraseña: los tokens con otra versión dejan de servir (V31). */
    @Column(name = "clave_version", nullable = false)
    private int claveVersion = 0;

    @Column(name = "clave_cambiada_en")
    private LocalDateTime claveCambiadaEn;

    /** La cuenta escondida de "Soporte YUZU" (V36): no entra con contraseña, no se lista ni cuenta para el plan. */
    @Column(nullable = false)
    private boolean soporte = false;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;
}