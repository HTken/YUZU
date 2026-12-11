package com.yuzu.backend.mesa;

public record MesaDto(
        Long id,
        Long salonId,
        String salon,
        String nombre,
        int capacidad,
        boolean activo,
        /** El código del QR de su carta (va en el enlace https://<restaurante>.yuzusato.com/carta/<codigo>). */
        String codigoQr) {

    public static MesaDto desde(Mesa m, String salon) {
        return new MesaDto(m.getId(), m.getSalonId(), salon, m.getNombre(), m.getCapacidad(), m.isActivo(),
                m.getCodigoQr());
    }
}
