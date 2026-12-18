package com.yuzu.backend.plataforma;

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
@Table(name = "administradores_plataforma")
@Getter
@Setter
public class AdministradorPlataforma {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String usuario;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(name = "clave_hash", nullable = false, length = 100)
    private String claveHash;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos = 0;

    @Column(name = "bloqueado_hasta")
    private LocalDateTime bloqueadoHasta;

    /** Secreto en Base32 de la app autenticadora (TOTP). Null = el administrador no activó el 2FA. */
    @Column(name = "totp_secret", length = 64)
    private String totpSecret;

    /** Sube en 1 cada vez que cambia su contraseña: los tokens con otra versión dejan de servir (ver V30). */
    @Column(name = "clave_version", nullable = false)
    private int claveVersion = 0;

    /** Cuándo cambió su contraseña desde Mi cuenta (UTC). Null = nunca. */
    @Column(name = "clave_cambiada_en")
    private LocalDateTime claveCambiadaEn;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;
}
