package com.yuzu.backend.auth;

/**
 * El correo de la cuenta propia, para Configuración > Seguridad. {@code pendiente}: el correo al que se mandó un código
 * que todavía no se escribe (vence en {@code pendienteVenceEn}, UTC ISO). {@code correoConfigurado}: si YUZU puede
 * mandar correos (si no, no tiene sentido pedir un código).
 */
public record MiCorreoDto(String correo, boolean confirmado, String confirmadoEn, String pendiente,
                          String pendienteVenceEn, boolean correoConfigurado) {
}
