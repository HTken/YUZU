package com.yuzu.backend.opciones;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Guarda lo elegido en un plato como JSON en la columna pedido_items.opciones (null si no se eligió nada). */
@Converter
public class OpcionesConverter implements AttributeConverter<List<OpcionElegida>, String> {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public String convertToDatabaseColumn(List<OpcionElegida> opciones) {
        return opciones == null || opciones.isEmpty() ? null : JSON.writeValueAsString(opciones);
    }

    @Override
    public List<OpcionElegida> convertToEntityAttribute(String columna) {
        return columna == null || columna.isBlank() ? new ArrayList<>()
                : new ArrayList<>(JSON.readValue(columna, new TypeReference<List<OpcionElegida>>() {
                }));
    }
}
