package com.yuzu.backend.compra;

public record ProveedorRequest(String nombre, String ruc, String contacto, String telefono, String correo,
                               String direccion, Integer diasCredito, String notas, Boolean activo, String rubro) {
}
