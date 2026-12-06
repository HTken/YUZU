package com.yuzu.backend.restaurante;

/**
 * Para saber a qué restaurante corresponde un dominio completo (por ejemplo "demo" de
 * "demo.yuzusato.com"). Sin Spring ni base de datos, para poder probarla sola.
 */
public final class ReglasDominio {

    private ReglasDominio() {
    }

    /**
     * El subdominio de {@code dominioCompleto} respecto de {@code dominioBase}, o {@code null} si
     * {@code dominioCompleto} no pertenece a {@code dominioBase} (o si no hay dominio base configurado).
     * Cadena vacía si {@code dominioCompleto} es exactamente el dominio base, sin subdominio.
     */
    public static String subdominioDe(String dominioCompleto, String dominioBase) {
        if (dominioCompleto == null || dominioBase == null || dominioBase.isBlank()) {
            return null;
        }
        String completo = dominioCompleto.trim().toLowerCase();
        String base = dominioBase.trim().toLowerCase();

        if (completo.equals(base)) {
            return "";
        }
        String sufijo = "." + base;
        if (completo.endsWith(sufijo)) {
            return completo.substring(0, completo.length() - sufijo.length());
        }
        return null;
    }
}
