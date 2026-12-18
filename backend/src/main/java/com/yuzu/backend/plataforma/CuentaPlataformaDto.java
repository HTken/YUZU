package com.yuzu.backend.plataforma;

/** Lo que Mi cuenta muestra de la cuenta propia. {@code claveCambiadaEn} en UTC (ISO); null = nunca la cambió. */
public record CuentaPlataformaDto(String usuario, String nombre, String claveCambiadaEn) {
}
