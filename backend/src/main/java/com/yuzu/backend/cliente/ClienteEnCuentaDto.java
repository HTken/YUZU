package com.yuzu.backend.cliente;

/** El cliente puesto en una cuenta: lo justo para mostrarlo en la mesa y en el cobro. */
public record ClienteEnCuentaDto(Long id, String dni, String nombre, int puntos) {

    public static ClienteEnCuentaDto desde(Cliente c) {
        return new ClienteEnCuentaDto(c.getId(), c.getDni(), c.getNombre(), c.getPuntos());
    }
}
